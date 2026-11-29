package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SlaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.SlaPrioridadeDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMapper;
import cn.iocoder.yudao.module.itsm.service.SlaService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Planilha dos SLAs. A primeira aba é a que a importação lê. O escalonamento de cada SLA e o padrão por prioridade vão
 * em abas só de consulta: a importação não mexe neles (o SLA já cadastrado mantém os níveis; o novo entra sem nenhum).
 */
@Service
public class PlanilhaSlas extends ImportacaoCadastro<SlaVOs.Sla, SlaVOs.Sla> {

    private static final String NOME = "nome", TIPO = "tipo", TEMPO = "tempo", UNIDADE = "unidade", CALENDARIO = "calendario",
            FIM_EXPEDIENTE = "fimExpediente", DESCRICAO = "descricao", ATIVO = "ativo";
    static final List<String> COLUNAS = List.of("SLA", "Mede", "Tempo", "Unidade", "Calendário", "Até o fim do expediente",
            "Descrição", "Situação");
    private static final String SEM_CALENDARIO = "24 horas, 7 dias";
    private static final String[] PRIORIDADES = {"Muito baixa", "Baixa", "Média", "Alta", "Muito alta", "Crítica"};

    @Resource
    private SlaService slaService;
    @Resource
    private EquipeMapper equipeMapper;
    @Resource
    private AdminUserApi adminUserApi;

    public List<Planilha.Aba> planilha() {
        List<SlaVOs.Sla> slas = slaService.listarSlas();
        Map<Long, String> calendarios = calendarios();
        Map<Long, String> nomesSla = new HashMap<>();
        slas.forEach(s -> nomesSla.put(s.getId(), s.getNome()));

        List<List<Object>> linhas = new ArrayList<>();
        List<List<Object>> niveis = new ArrayList<>();
        Map<Long, String> equipes = new HashMap<>();
        equipeMapper.selectList().forEach(e -> equipes.put(e.getId(), e.getNome()));
        Map<Long, String> tecnicos = new HashMap<>();
        adminUserApi.getUserMap(slas.stream().flatMap(s -> s.getNiveis().stream()).map(SlaVOs.Nivel::getAtribuirTecnicoId)
                .filter(Objects::nonNull).toList()).forEach((id, u) -> tecnicos.put(id, u.getUsername()));
        for (SlaVOs.Sla s : slas) {
            linhas.add(new ArrayList<>(Arrays.asList(s.getNome(), tipo(s.getTipo()), s.getTempo(), unidade(s.getUnidade()),
                    s.getCalendarioId() == null ? SEM_CALENDARIO : calendarios.get(s.getCalendarioId()),
                    Planilha.simNao(s.getFimExpediente()), s.getDescricao(), ativo(s.getAtivo()))));
            for (SlaVOs.Nivel n : s.getNiveis()) {
                niveis.add(new ArrayList<>(Arrays.asList(s.getNome(), n.getNome(), n.getMinutos(),
                        equipes.get(n.getAtribuirEquipeId()), tecnicos.get(n.getAtribuirTecnicoId()),
                        n.getNovaPrioridade() == null ? null : PRIORIDADES[n.getNovaPrioridade() - 1], ativo(n.getAtivo()))));
            }
        }
        List<List<Object>> porPrioridade = new ArrayList<>();
        for (SlaPrioridadeDO p : slaService.listarPorPrioridade()) {
            porPrioridade.add(new ArrayList<>(Arrays.asList(PRIORIDADES[p.getPrioridade() - 1],
                    nomesSla.get(p.getSlaAtendimentoId()), nomesSla.get(p.getSlaSolucaoId()))));
        }
        return List.of(new Planilha.Aba("SLAs", COLUNAS, linhas),
                new Planilha.Aba("Escalonamento (consulta)", List.of("SLA", "Nível", "Minutos em relação ao prazo",
                        "Atribuir à equipe", "Atribuir ao técnico (login)", "Nova prioridade", "Situação"), niveis),
                new Planilha.Aba("Por prioridade (consulta)", List.of("Prioridade", "SLA de atendimento", "SLA de solução"),
                        porPrioridade));
    }

    @Override
    protected String recurso() {
        return "slas";
    }

    @Override
    protected Map<String, String> titulos() {
        Map<String, String> t = new HashMap<>();
        t.put("sla", NOME);
        t.put("nome", NOME);
        t.put("mede", TIPO);
        t.put("tipo", TIPO);
        t.put("tempo", TEMPO);
        t.put("prazo", TEMPO);
        t.put("unidade", UNIDADE);
        t.put("calendario", CALENDARIO);
        t.put("ateofimdoexpediente", FIM_EXPEDIENTE);
        t.put("fimdoexpediente", FIM_EXPEDIENTE);
        t.put("descricao", DESCRICAO);
        t.put("situacao", ATIVO);
        return t;
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "SLA";
    }

    @Override
    protected List<SlaVOs.Sla> existentes() {
        return slaService.listarSlas();
    }

    @Override
    protected Long id(SlaVOs.Sla e) {
        return e.getId();
    }

    @Override
    protected String nome(SlaVOs.Sla e) {
        return e.getNome();
    }

    @Override
    protected boolean retiravel(SlaVOs.Sla e) {
        return !Boolean.FALSE.equals(e.getAtivo());
    }

    @Override
    protected SlaVOs.Sla montar(Map<String, String> c, SlaVOs.Sla atual, Set<String> novosAntes) {
        SlaVOs.Sla vo = new SlaVOs.Sla();
        boolean n = atual == null;
        vo.setId(n ? null : atual.getId());
        vo.setNome(n ? vazio(c.get(NOME)) : atual.getNome());
        Integer tipo = lerTipo(c.get(TIPO));
        if (n && tipo == null) {
            throw new IllegalArgumentException("informe o que o SLA mede: Atendimento ou Solução");
        }
        if (!n && tipo != null && !tipo.equals(atual.getTipo())) {
            // categorias e prioridades apontam para ele pelo tipo: trocar quebraria esses vínculos
            throw new IllegalArgumentException("o SLA \"" + atual.getNome() + "\" mede " + tipo(atual.getTipo()).toLowerCase()
                    + " e isso não muda pela planilha: crie outro SLA");
        }
        vo.setTipo(n ? tipo : atual.getTipo());
        vo.setTempo(inteiro(c, TEMPO, n ? null : atual.getTempo(), "o tempo"));
        if (vo.getTempo() == null) {
            throw new IllegalArgumentException("informe o tempo");
        }
        String unidade = lerUnidade(c.get(UNIDADE));
        vo.setUnidade(unidade != null ? unidade : n ? null : atual.getUnidade());
        if (vo.getUnidade() == null) {
            throw new IllegalArgumentException("informe a unidade: minutos, horas, dias ou meses");
        }
        vo.setCalendarioId(c.containsKey(CALENDARIO) ? calendario(c.get(CALENDARIO)) : n ? null : atual.getCalendarioId());
        vo.setFimExpediente(simNao(c, FIM_EXPEDIENTE, n ? null : atual.getFimExpediente(), false));
        vo.setDescricao(texto(c, DESCRICAO, n ? null : atual.getDescricao()));
        vo.setAtivo(situacao(c, ATIVO, n ? null : atual.getAtivo()));
        // o salvar substitui os níveis: o SLA cadastrado fica com os que tem
        vo.setNiveis(n ? new ArrayList<>() : new ArrayList<>(atual.getNiveis()));
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(SlaVOs.Sla atual, SlaVOs.Sla novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        SlaVOs.Sla de = n ? new SlaVOs.Sla() : atual;
        Map<Long, String> calendarios = calendarios();
        comparar(m, "Mede", n ? null : tipo(de.getTipo()), tipo(novo.getTipo()));
        comparar(m, "Tempo", de.getTempo(), novo.getTempo());
        comparar(m, "Unidade", n ? null : unidade(de.getUnidade()), unidade(novo.getUnidade()));
        comparar(m, "Calendário", n ? null : de.getCalendarioId() == null ? SEM_CALENDARIO : calendarios.get(de.getCalendarioId()),
                novo.getCalendarioId() == null ? SEM_CALENDARIO : calendarios.get(novo.getCalendarioId()));
        compararSimNao(m, "Até o fim do expediente", de.getFimExpediente(), novo.getFimExpediente(), n);
        comparar(m, "Descrição", de.getDescricao(), novo.getDescricao());
        comparar(m, "Situação", n ? null : ativo(de.getAtivo()), ativo(novo.getAtivo()));
        return m;
    }

    @Override
    protected void gravar(SlaVOs.Sla novo) {
        slaService.salvarSla(novo);
    }

    @Override
    protected void retirar(SlaVOs.Sla e) {
        e.setAtivo(false);
        slaService.salvarSla(e);
    }

    @Override
    protected String aviso(SlaVOs.Sla e) {
        return "Deixa de ser escolhido para chamados novos; os chamados que já têm este SLA continuam com o prazo.";
    }

    // ----------------------------------------------------------------

    private static String tipo(Integer tipo) {
        return tipo == null ? null : tipo == SlaService.TIPO_ATENDIMENTO ? "Atendimento" : "Solução";
    }

    private static Integer lerTipo(String valor) {
        String v = vazio(valor);
        if (v == null) {
            return null;
        }
        String t = Planilha.titulo(v);
        if (t.startsWith("atend") || t.equals("tto") || t.equals("assumir")) {
            return SlaService.TIPO_ATENDIMENTO;
        }
        if (t.startsWith("solu") || t.equals("ttr")) {
            return SlaService.TIPO_SOLUCAO;
        }
        throw new IllegalArgumentException("use Atendimento ou Solução em vez de \"" + v + "\"");
    }

    private static String unidade(String u) {
        return u == null ? null : switch (u) {
            case "minuto" -> "minutos";
            case "hora" -> "horas";
            case "dia" -> "dias";
            case "mes" -> "meses";
            default -> u;
        };
    }

    private static String lerUnidade(String valor) {
        String v = vazio(valor);
        if (v == null) {
            return null;
        }
        String t = Planilha.titulo(v);
        if (t.startsWith("min")) {
            return "minuto";
        }
        if (t.startsWith("hora") || t.equals("h")) {
            return "hora";
        }
        if (t.startsWith("dia")) {
            return "dia";
        }
        if (t.startsWith("mes")) {
            return "mes";
        }
        throw new IllegalArgumentException("use minutos, horas, dias ou meses em vez de \"" + v + "\"");
    }

    private static String ativo(Boolean ativo) {
        return Boolean.FALSE.equals(ativo) ? "Inativo" : "Ativo";
    }

    private Map<Long, String> calendarios() {
        Map<Long, String> m = new HashMap<>();
        slaService.listarCalendarios().forEach(c -> m.put(c.getId(), c.getNome()));
        return m;
    }

    /** Em branco ou "24 horas, 7 dias" = sem calendário */
    private Long calendario(String valor) {
        String nome = vazio(valor);
        if (nome == null || chave(nome).equals(chave(SEM_CALENDARIO)) || Planilha.titulo(nome).equals("24x7")) {
            return null;
        }
        List<SlaVOs.Calendario> achados = slaService.listarCalendarios().stream().filter(c -> chave(c.getNome()).equals(chave(nome))).toList();
        if (achados.isEmpty()) {
            throw new IllegalArgumentException("calendário \"" + nome + "\" não encontrado: importe primeiro a planilha de calendários");
        }
        return achados.get(0).getId();
    }

}
