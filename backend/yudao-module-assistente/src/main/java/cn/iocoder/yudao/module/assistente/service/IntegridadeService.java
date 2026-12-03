package cn.iocoder.yudao.module.assistente.service;

import cn.iocoder.yudao.module.identidade.service.HigieneAdService;
import cn.iocoder.yudao.module.infraestrutura.controller.admin.vo.InfraVOs;
import cn.iocoder.yudao.module.infraestrutura.service.BackupService;
import cn.iocoder.yudao.module.infraestrutura.service.CapacidadeService;
import cn.iocoder.yudao.module.infraestrutura.service.RotinaRegistro;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AlertaVOs;
import cn.iocoder.yudao.module.inventario.service.AlertaInventarioService;
import cn.iocoder.yudao.module.inventario.service.AtivoService;
import cn.iocoder.yudao.module.inventario.service.ConsistenciaInventarioService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;

/**
 * Checkup do CO-TI numa resposta só (ferramenta "integridade_coti" do Assistente e do MCP, e o GET /saude): a
 * plataforma (backup, espaço, rotinas, filas de e-mail e webhooks, migrações do banco) e o inventário (inconsistências,
 * patrimônio, cobertura de unidades, alertas, agentes sem contato). Cada parte só aparece para quem tem a permissão
 * dela, e uma parte que falha não derruba as outras.
 */
@Slf4j
@Service
public class IntegridadeService {

    /** ok | atencao | problema, do melhor para o pior */
    static final List<String> NIVEIS = List.of("ok", "atencao", "problema");

    @Resource
    private PermissionApi permissionApi;
    @Resource
    private BackupService backupService;
    @Resource
    private CapacidadeService capacidadeService;
    @Resource
    private RotinaRegistro rotinaRegistro;
    @Resource
    private ConsistenciaInventarioService consistenciaService;
    @Resource
    private AlertaInventarioService alertaInventarioService;
    @Resource
    private AtivoService ativoService;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private HigieneAdService higieneAdService;
    @Resource
    private cn.iocoder.yudao.module.itsm.service.TermoService termoService;

    /** Um ponto do checkup: o nível, o que foi visto e o detalhe (para quem quiser investigar). */
    public record Item(String area, String nivel, String resumo, Object detalhe) {
    }

    public record Resultado(String situacao, LocalDateTime verificadoEm, List<Item> itens) {
    }

    public Resultado verificar(Long userId) {
        List<Item> itens = new ArrayList<>();
        if (pode(userId, "infra:capacidade:query")) {
            parte(itens, "backup", this::backup);
            parte(itens, "espaco", this::espaco);
            parte(itens, "rotinas", this::rotinas);
            parte(itens, "filas", this::filas);
            parte(itens, "banco", this::migracoes);
        }
        if (pode(userId, "infra:ad:query")) {
            parte(itens, "ad", this::higieneAd);
        }
        if (pode(userId, "inventario:ativo:query")) {
            parte(itens, "inventario", this::inventario);
            parte(itens, "alertas", this::alertas);
        }
        if (pode(userId, "itsm:estoque:query")) {
            parte(itens, "termos", this::termos);
        }
        String pior = itens.stream().map(Item::nivel).max(Comparator.comparingInt(NIVEIS::indexOf)).orElse("ok");
        return new Resultado(itens.isEmpty() ? "sem_permissao" : pior, LocalDateTime.now(), itens);
    }

    private boolean pode(Long userId, String permissao) {
        return userId != null && permissionApi.hasAnyPermissions(userId, permissao);
    }

    private static void parte(List<Item> itens, String area, Supplier<Item> f) {
        try {
            itens.add(f.get());
        } catch (RuntimeException e) {
            log.warn("[integridade][{}: {}]", area, e.getMessage());
            itens.add(new Item(area, "atencao", "não foi possível verificar: " + e.getMessage(), null));
        }
    }

    // ======================================================================================= plataforma

    private Item backup() {
        InfraVOs.Backup b = backupService.situacao();
        String nivel = switch (b.situacao()) {
            case "ok" -> "ok";
            case "sem_pasta" -> "atencao";
            default -> "problema";
        };
        return new Item("backup", nivel, b.mensagem(), b);
    }

    private Item espaco() {
        InfraVOs.Capacidade c = capacidadeService.obter();
        String nivel = c.percentual() >= 90 ? "problema" : c.percentual() >= 80 ? "atencao" : "ok";
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("percentual_usado", c.percentual());
        d.put("livre_gb", c.livreBytes() / (1024L * 1024 * 1024));
        d.put("dados_do_coti_gb", c.dadosBytes() / (1024L * 1024 * 1024));
        d.put("dias_ate_encher", c.diasAteEncher());
        d.put("maiores_areas", c.areas().stream().sorted(Comparator.comparingLong(InfraVOs.Area::bytes).reversed()).limit(5)
                .map(a -> a.rotulo() + ": " + a.bytes() / (1024 * 1024) + " MB").toList());
        return new Item("espaco", nivel, c.percentual() + "% do espaço usado"
                + (c.diasAteEncher() == null ? "" : "; enche em cerca de " + c.diasAteEncher() + " dias"), d);
    }

    private Item rotinas() {
        List<InfraVOs.Rotina> l = rotinaRegistro.listar();
        LocalDateTime corte = LocalDateTime.now().minusHours(24);
        List<Map<String, Object>> comErro = l.stream().filter(r -> "erro".equals(r.status()) && r.ultimaFalha() != null
                && r.ultimaFalha().isAfter(corte)).map(r -> Map.<String, Object>of("rotina", r.rotulo(), "erro",
                Objects.toString(r.ultimoErro(), ""), "ultima_falha", r.ultimaFalha())).toList();
        // rotina que rodava e parou: sem execução há mais de 2 dias (as de hora em hora e de minuto)
        List<String> paradas = l.stream().filter(r -> r.ultimaExecucao() != null && r.ultimaExecucao().isBefore(LocalDateTime.now().minusDays(2))
                && r.execucoes() > 10).map(InfraVOs.Rotina::rotulo).toList();
        String nivel = !comErro.isEmpty() ? "problema" : !paradas.isEmpty() ? "atencao" : "ok";
        return new Item("rotinas", nivel, comErro.isEmpty() && paradas.isEmpty() ? l.size() + " rotinas agendadas sem erro"
                : comErro.size() + " com erro nas últimas 24 h, " + paradas.size() + " sem rodar há mais de 2 dias",
                Map.of("com_erro", comErro, "paradas", paradas));
    }

    private Item filas() {
        Map<String, Object> d = new LinkedHashMap<>();
        jdbcTemplate.query("""
                SELECT count(*) FILTER (WHERE status IN ('pendente', 'enviando') AND criado_em < now() - interval '30 minutes') AS email_atrasado,
                       count(*) FILTER (WHERE status = 'erro' AND criado_em >= now() - interval '7 days') AS email_erro
                FROM itsm.email_saida
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            d.put("emails_parados_ha_mais_de_30_min", rs.getLong("email_atrasado"));
            d.put("emails_com_erro_7_dias", rs.getLong("email_erro"));
        });
        jdbcTemplate.query("SELECT count(*) FILTER (WHERE status = 'erro' AND criado_em >= now() - interval '7 days') AS erro"
                + " FROM integracao.entrega", (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                d.put("webhooks_com_erro_7_dias", rs.getLong("erro")));
        long parados = ((Number) d.getOrDefault("emails_parados_ha_mais_de_30_min", 0L)).longValue();
        long erros = ((Number) d.getOrDefault("emails_com_erro_7_dias", 0L)).longValue()
                + ((Number) d.getOrDefault("webhooks_com_erro_7_dias", 0L)).longValue();
        String nivel = parados > 0 ? "problema" : erros > 0 ? "atencao" : "ok";
        return new Item("filas", nivel, parados > 0 ? parados + " e-mail(s) parado(s) na fila"
                : erros > 0 ? erros + " envio(s) com erro nos últimos 7 dias" : "filas de e-mail e webhooks em dia", d);
    }

    private Item migracoes() {
        List<Map<String, Object>> falhas = jdbcTemplate.queryForList(
                "SELECT version, description FROM flyway_schema_history WHERE NOT success ORDER BY installed_rank");
        String versao = jdbcTemplate.queryForObject(
                "SELECT max(version::int)::text FROM flyway_schema_history WHERE success AND version ~ '^[0-9]+$'", String.class);
        return new Item("banco", falhas.isEmpty() ? "ok" : "problema", falhas.isEmpty() ? "migrações do banco em dia (V" + versao + ")"
                : falhas.size() + " migração(ões) com falha", Map.of("versao", Objects.toString(versao, ""), "falhas", falhas));
    }

    // ======================================================================================= AD

    private Item higieneAd() {
        HigieneAdService.Resultado r = higieneAdService.resultado(90, 180);
        if (!r.isAdLigado()) {
            return new Item("ad", "ok", "login pelo AD desligado: sem higiene a verificar", null);
        }
        if (r.getUltimaVarredura() == null) {
            return new Item("ad", "atencao", "o AD ainda não foi varrido (roda todo dia de manhã, ou em Infraestrutura → Higiene do AD)", null);
        }
        Map<String, Integer> c = r.getContagens();
        boolean velha = r.getUltimaVarredura().isBefore(LocalDateTime.now().minusDays(2));
        String nivel = c.getOrDefault(HigieneAdService.DESATIVADO_NO_COTI, 0) > 0 ? "problema"
                : velha || c.getOrDefault(HigieneAdService.SEM_USO, 0) > 0 || c.getOrDefault(HigieneAdService.SENHA_NUNCA_EXPIRA, 0) > 0
                ? "atencao" : "ok";
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("ultima_varredura", r.getUltimaVarredura());
        d.put("contas", r.getContas());
        d.put("ativas", r.getAtivas());
        d.put("achados", c);
        d.put("exemplos", r.getLista().stream().limit(15).map(x -> Map.of("login", x.getLogin(), "achados", x.getAchados())).toList());
        return new Item("ad", nivel, r.getAtivas() + " contas ativas no AD: " + c.get(HigieneAdService.DESATIVADO_NO_COTI)
                + " de pessoas desativadas no CO-TI, " + c.get(HigieneAdService.SEM_USO) + " sem uso há 90 dias, "
                + c.get(HigieneAdService.PRIVILEGIADA) + " privilegiadas, " + c.get(HigieneAdService.SENHA_NUNCA_EXPIRA)
                + " com senha que nunca expira" + (velha ? " (varredura de mais de 2 dias)" : ""), d);
    }

    // ======================================================================================= inventário

    private Item inventario() {
        ConsistenciaInventarioService.Resultado r = consistenciaService.verificar();
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("ativos_verificados", r.getAtivos());
        d.put("unidade_diferente_da_faixa", r.getUnidadeErrada());
        d.put("sem_ip_em_faixa", r.getSemFaixa());
        d.put("usuario_diferente_do_login", r.getUsuarioErrado());
        d.put("computadores_sem_patrimonio", r.getSemPatrimonio());
        // listas longas vão com o total e os primeiros: o checkup precisa caber numa resposta
        d.put("patrimonios_repetidos", resumo(r.getPatrimoniosRepetidos(), 15));
        d.put("setores_fora_de_unidade", resumo(r.getSetoresForaDeUnidade(), 15));
        d.put("unidades_sem_faixa", resumo(r.getUnidadesSemFaixa(), 25));
        d.put("redes_sem_faixa", resumo(r.getRedesSemFaixa(), 15));
        d.put("exemplos_sem_patrimonio", resumo(r.getExemplosSemPatrimonio(), 10));
        d.put("exemplos", r.getItens().stream().limit(15).toList());
        Map<String, Long> c = ativoService.contagens();
        d.put("contagens", c);
        int graves = r.getUnidadeErrada() + r.getPatrimoniosRepetidos().size();
        int leves = r.getUsuarioErrado() + r.getSemPatrimonio() + r.getSetoresForaDeUnidade().size();
        String nivel = graves > 0 ? "problema" : leves > 0 || !r.getUnidadesSemFaixa().isEmpty() ? "atencao" : "ok";
        return new Item("inventario", nivel, r.getAtivos() + " ativos: " + r.getUnidadeErrada() + " com unidade diferente da faixa, "
                + r.getUsuarioErrado() + " com usuário diferente do login, " + r.getSemPatrimonio() + " computador(es) sem patrimônio, "
                + r.getPatrimoniosRepetidos().size() + " patrimônio(s) repetido(s), " + r.getSetoresForaDeUnidade().size()
                + " setor(es) fora de unidade, " + r.getUnidadesSemFaixa().size() + " unidade(s) sem faixa de IP", d);
    }

    // ======================================================================================= estoque

    private Item termos() {
        var c = termoService.contagens();
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("aguardando_assinatura", c.getPendentes());
        d.put("pendentes_ha_mais_de_7_dias", c.getAtrasados());
        d.put("assinados", c.getAssinados());
        return new Item("termos", c.getAtrasados() > 0 ? "atencao" : "ok", c.getPendentes() + " termo(s) de responsabilidade aguardando "
                + "assinatura (" + c.getAtrasados() + " há mais de 7 dias), " + c.getAssinados() + " assinado(s)", d);
    }

    /** Total e os primeiros itens de uma lista. */
    static Map<String, Object> resumo(List<?> l, int primeiros) {
        return Map.of("total", l.size(), "primeiros", l.stream().limit(primeiros).toList());
    }

    private Item alertas() {
        List<Map<String, Object>> abertos = new ArrayList<>();
        long total = 0;
        for (AlertaVOs.Regra r : alertaInventarioService.regras()) {
            if (r.getAbertos() != null && r.getAbertos() > 0) {
                abertos.add(Map.of("regra", r.getNome(), "abertos", r.getAbertos(), "regra_ligada", Boolean.TRUE.equals(r.getAtivo())));
                total += r.getAbertos();
            }
        }
        return new Item("alertas", total > 0 ? "atencao" : "ok", total + " alerta(s) do inventário em aberto", abertos);
    }

}
