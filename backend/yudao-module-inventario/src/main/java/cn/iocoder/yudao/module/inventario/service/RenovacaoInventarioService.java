package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Plano de renovação: os computadores em uso que precisam ser substituídos ou melhorados, pelos dados que o agente já
 * traz (memória, tipo de disco, sistema sem suporte), somados por unidade (subsetores na unidade "mãe"). As consultas
 * passam pelo escopo de unidade de quem pergunta.
 */
@Service
public class RenovacaoInventarioService {

    /** Até 4 GB (com folga: o agente informa 3,9 GB numa máquina de 4 GB com vídeo compartilhado) */
    static final int ATE_4GB = 4_608;
    /** Menos de 8 GB (7,5 GB ainda conta como 8 GB) */
    static final int MENOS_DE_8GB = 7_680;
    static final int LIMITE_MAQUINAS = 3_000;

    @Resource
    private AtivoService ativoService;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private AuditoriaService auditoriaService;
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** substituir | melhorar | ok, e o que fazer */
    public record Avaliacao(String acao, List<String> motivos, boolean ssd, boolean memoria, boolean sistema) {
    }

    @Data
    public static class Maquina {
        private Long id;
        private String nome;
        private String patrimonio;
        private String unidade;
        private String acao;
        private List<String> motivos;
        private Integer memoriaGb;
        private String disco;
        private String sistema;
    }

    @Data
    public static class Unidade {
        private String unidade;
        private long computadores;
        private long substituir;
        private long ssd;
        private long memoria;
        private long sistema;
    }

    @Data
    public static class Resultado {
        private long computadores;
        private long substituir;
        private long melhorar;
        private long ssd;
        private long memoria;
        private long sistema;
        private List<Unidade> porUnidade = new ArrayList<>();
        private List<Maquina> maquinas = new ArrayList<>();
        private boolean cortado;
        /** No estoque da GTI, prontos para usar: SSDs, memórias (peças) e computadores */
        private long estoqueSsd;
        private long estoqueMemoria;
        private long estoqueComputadores;
    }

    /**
     * Regras (só dados do agente; nada de palpite pela idade):
     * <ul>
     *   <li><b>substituir</b>: até 4 GB de memória; ou sistema sem suporte com menos de 8 GB (não aguenta o sistema atual);</li>
     *   <li><b>melhorar</b>: só HD (trocar por SSD); menos de 8 GB (mais memória); sistema sem suporte (atualizar).</li>
     * </ul>
     */
    static Avaliacao avaliar(Integer memoriaMb, String discoTipo, boolean semSuporte) {
        List<String> motivos = new ArrayList<>();
        boolean poucaMemoria = memoriaMb != null && memoriaMb < MENOS_DE_8GB;
        boolean muitoPouca = memoriaMb != null && memoriaMb <= ATE_4GB;
        boolean hd = "hdd".equals(discoTipo);
        if (muitoPouca || (semSuporte && poucaMemoria)) {
            if (muitoPouca) {
                motivos.add("memória de " + Math.round(memoriaMb / 1024.0) + " GB");
            }
            if (semSuporte) {
                motivos.add("sistema sem suporte" + (muitoPouca ? "" : " e menos de 8 GB para atualizar"));
            }
            if (hd) {
                motivos.add("só HD");
            }
            return new Avaliacao("substituir", motivos, false, false, false);
        }
        if (hd) {
            motivos.add("só HD: trocar por SSD");
        }
        if (poucaMemoria) {
            motivos.add("menos de 8 GB: aumentar a memória");
        }
        if (semSuporte) {
            motivos.add("sistema sem suporte: atualizar");
        }
        return new Avaliacao(motivos.isEmpty() ? "ok" : "melhorar", motivos, hd, poucaMemoria, semSuporte);
    }

    /** @param deptId unidade (com os subsetores), ou nulo para todas */
    public Resultado planejar(Long deptId) {
        AtivoVOs.PaginaReq req = new AtivoVOs.PaginaReq();
        req.setTipo("computador");
        req.setSituacao("em_uso");
        req.setDeptId(deptId);
        List<AtivoDO> ativos = ativoService.filtrar(req);
        Map<Long, String> unidades = unidadeRedeService.unidadeDe(
                ativos.stream().map(AtivoDO::getDeptId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Resultado r = new Resultado();
        Map<String, Unidade> porUnidade = new TreeMap<>();
        List<Maquina> maquinas = new ArrayList<>();
        for (AtivoDO a : ativos) {
            String nomeUnidade = a.getDeptId() == null ? "(sem unidade)" : unidades.getOrDefault(a.getDeptId(), "(sem unidade)");
            Unidade u = porUnidade.computeIfAbsent(nomeUnidade, k -> {
                Unidade x = new Unidade();
                x.setUnidade(k);
                return x;
            });
            u.setComputadores(u.getComputadores() + 1);
            r.setComputadores(r.getComputadores() + 1);
            Avaliacao av = avaliar(a.getMemoriaMb(), a.getDiscoTipo(), Boolean.TRUE.equals(a.getSoSemSuporte()));
            if ("ok".equals(av.acao())) {
                continue;
            }
            if ("substituir".equals(av.acao())) {
                u.setSubstituir(u.getSubstituir() + 1);
                r.setSubstituir(r.getSubstituir() + 1);
            } else {
                r.setMelhorar(r.getMelhorar() + 1);
                if (av.ssd()) {
                    u.setSsd(u.getSsd() + 1);
                    r.setSsd(r.getSsd() + 1);
                }
                if (av.memoria()) {
                    u.setMemoria(u.getMemoria() + 1);
                    r.setMemoria(r.getMemoria() + 1);
                }
                if (av.sistema()) {
                    u.setSistema(u.getSistema() + 1);
                    r.setSistema(r.getSistema() + 1);
                }
            }
            Maquina m = new Maquina();
            m.setId(a.getId());
            m.setNome(a.getNome());
            m.setPatrimonio(a.getPatrimonio());
            m.setUnidade(nomeUnidade);
            m.setAcao(av.acao());
            m.setMotivos(av.motivos());
            m.setMemoriaGb(a.getMemoriaMb() == null ? null : (int) Math.round(a.getMemoriaMb() / 1024.0));
            m.setDisco(a.getDiscoTipo());
            m.setSistema(a.getSoNome());
            maquinas.add(m);
        }
        // as unidades que mais precisam primeiro: substituições, depois melhorias
        r.getPorUnidade().addAll(porUnidade.values().stream()
                .sorted(Comparator.comparingLong(Unidade::getSubstituir).thenComparingLong(x -> x.getSsd() + x.getMemoria() + x.getSistema())
                        .reversed()).toList());
        maquinas.sort(Comparator.comparing((Maquina m) -> "substituir".equals(m.getAcao()) ? 0 : 1)
                .thenComparing(Maquina::getUnidade).thenComparing(m -> m.getNome().toLowerCase(Locale.ROOT)));
        r.setCortado(maquinas.size() > LIMITE_MAQUINAS);
        r.getMaquinas().addAll(maquinas.stream().limit(LIMITE_MAQUINAS).toList());
        estoque(r);
        return r;
    }

    /**
     * O que o estoque da GTI tem para a renovação, pelos tipos padrão (HD/SSD, Memória, Computador): SSD é o item de
     * HD/SSD com "SSD" na descrição; memória conta o saldo (controle por quantidade).
     */
    void estoque(Resultado r) {
        try {
            jdbcTemplate.query("""
                    SELECT count(*) FILTER (WHERE lower(t.nome) LIKE 'hd%' AND i.descricao ILIKE '%ssd%' AND i.situacao = 'disponivel') AS ssd,
                           coalesce(sum(i.quantidade) FILTER (WHERE lower(t.nome) LIKE 'mem%' AND i.situacao <> 'baixado'), 0) AS memoria,
                           count(*) FILTER (WHERE lower(t.nome) LIKE 'computador%' AND i.situacao = 'disponivel') AS computadores
                    FROM itsm.estoque_item i JOIN itsm.estoque_tipo t ON t.id = i.tipo_id AND t.deleted = 0
                    WHERE i.deleted = 0
                    """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                r.setEstoqueSsd(rs.getLong("ssd"));
                r.setEstoqueMemoria(rs.getLong("memoria"));
                r.setEstoqueComputadores(rs.getLong("computadores"));
            });
        } catch (RuntimeException e) {
            // sem o estoque (ou sem acesso a ele) o plano continua valendo
        }
    }

    static final Map<String, String> DISCOS = Map.of("ssd", "SSD", "hdd", "HD", "misto", "SSD + HD", "desconhecido", "Não identificado");

    public List<Planilha.Aba> exportar(Long deptId, Long userId) {
        Resultado r = planejar(deptId);
        List<List<Object>> unidades = r.getPorUnidade().stream().<List<Object>>map(u -> Arrays.asList(u.getUnidade(), u.getComputadores(),
                u.getSubstituir(), u.getSsd(), u.getMemoria(), u.getSistema())).collect(Collectors.toList());
        List<List<Object>> maquinas = r.getMaquinas().stream().<List<Object>>map(m -> Arrays.asList(m.getUnidade(), m.getNome(), m.getPatrimonio(),
                "substituir".equals(m.getAcao()) ? "Substituir" : "Melhorar", String.join("; ", m.getMotivos()), m.getMemoriaGb(),
                DISCOS.getOrDefault(Objects.toString(m.getDisco(), ""), m.getDisco()), m.getSistema())).collect(Collectors.toList());
        auditoriaService.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "inventario_renovacao", "linhas", maquinas.size()));
        return List.of(
                new Planilha.Aba("Por unidade", List.of("Unidade", "Computadores em uso", "Substituir", "Trocar por SSD", "Aumentar memória",
                        "Atualizar sistema"), unidades),
                new Planilha.Aba("Máquinas", List.of("Unidade", "Máquina", "Patrimônio", "Ação", "Motivos", "Memória (GB)", "Disco", "Sistema"),
                        maquinas));
    }

}
