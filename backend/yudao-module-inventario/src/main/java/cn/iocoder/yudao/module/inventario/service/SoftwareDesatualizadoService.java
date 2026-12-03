package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SoftwareDesatualizadoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.SoftwareRegraDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbSoftwareRegraMapper;
import cn.iocoder.yudao.module.inventario.dominio.SoftwareDesatualizado;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.REGRA_SOFTWARE_INVALIDA;

/**
 * Softwares desatualizados e sem suporte nos computadores em uso, pelas regras de {@code cmdb.software_regra} sobre o que
 * o agente OCS informou. A versão "mais recente" de cada regra é a maior vista em todo o parque; a lista respeita o escopo
 * de unidade de quem consulta.
 */
@Service
public class SoftwareDesatualizadoService {

    /** A tela mostra até isto; a planilha leva tudo */
    static final int LISTA_MAXIMA = 3000;

    @Resource
    private CmdbSoftwareRegraMapper cmdbSoftwareRegraMapper;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private DeptApi deptApi;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private AuditoriaService auditoriaService;

    /**
     * Um computador diante de uma regra, já avaliado (situação nula = em dia). Vários itens do catálogo podem cair na mesma
     * regra (o Office 2016 aparece em uns dez componentes): viram uma linha só, com a pior versão.
     */
    record Instalacao(Long ativoId, List<String> softwares, String versao, SoftwareRegraDO regra, String situacao, String referencia) {
    }

    /** O parque inteiro avaliado: instalações que casaram com alguma regra e os nomes do catálogo de cada regra. */
    record Avaliacao(List<Instalacao> instalacoes, Map<Long, String> referencias, Map<Long, List<String>> softwares) {
    }

    // ------------------------------------------------------------------ avaliação

    Avaliacao avaliar() {
        List<SoftwareRegraDO> regras = cmdbSoftwareRegraMapper.selectList(new LambdaQueryWrapperX<SoftwareRegraDO>()
                .eq(SoftwareRegraDO::getAtivo, true).orderByAsc(SoftwareRegraDO::getId));
        Map<Long, SoftwareDesatualizado.Regra> preparadas = new LinkedHashMap<>();
        regras.forEach(r -> preparadas.put(r.getId(), SoftwareDesatualizado.Regra.de(r.getId(), r.getTipo(), r.getPadrao(), r.getExcluir(),
                r.getVersaoMinima(), r.getTolerancia())));
        Map<Long, SoftwareRegraDO> porId = regras.stream().collect(Collectors.toMap(SoftwareRegraDO::getId, r -> r));
        // catálogo → a primeira regra que casa
        Map<Long, Long> regraDoSoftware = new HashMap<>();
        Map<Long, String> nomeDoSoftware = new HashMap<>();
        Map<Long, List<String>> softwares = new HashMap<>();
        if (!preparadas.isEmpty()) {
            jdbcTemplate.query("SELECT id, nome FROM cmdb.software WHERE deleted = 0", (RowCallbackHandler) rs -> {
                String nome = rs.getString("nome");
                for (SoftwareDesatualizado.Regra r : preparadas.values()) {
                    if (r.casa(nome)) {
                        regraDoSoftware.put(rs.getLong("id"), r.id());
                        nomeDoSoftware.put(rs.getLong("id"), nome);
                        softwares.computeIfAbsent(r.id(), k -> new ArrayList<>()).add(nome);
                        break;
                    }
                }
            });
        }
        if (regraDoSoftware.isEmpty()) {
            return new Avaliacao(List.of(), Map.of(), softwares);
        }
        record Bruta(Long ativoId, Long softwareId, String versao) {
        }
        List<Bruta> brutas = new ArrayList<>();
        jdbcTemplate.query("""
                        SELECT x.ativo_id, x.software_id, x.versao FROM cmdb.ativo_software x
                        JOIN cmdb.ativo a ON a.id = x.ativo_id AND a.deleted = 0 AND a.situacao = 'em_uso' AND a.mesclado_em IS NULL
                         AND a.tipo = ANY (?)
                        WHERE x.deleted = 0 AND x.software_id = ANY (?)
                        """,
                ps -> {
                    ps.setArray(1, ps.getConnection().createArrayOf("varchar", AlertaInventarioService.COMPUTADORES.toArray()));
                    ps.setArray(2, ps.getConnection().createArrayOf("bigint", regraDoSoftware.keySet().toArray()));
                },
                (RowCallbackHandler) rs -> brutas.add(new Bruta(rs.getLong("ativo_id"), rs.getLong("software_id"), rs.getString("versao"))));
        // a mais recente de cada regra, no parque inteiro
        Map<Long, List<String>> versoes = new HashMap<>();
        brutas.stream().filter(b -> !preparadas.get(regraDoSoftware.get(b.softwareId())).excluiVersao(b.versao()))
                .forEach(b -> versoes.computeIfAbsent(regraDoSoftware.get(b.softwareId()), k -> new ArrayList<>()).add(b.versao()));
        Map<Long, String> referencias = new HashMap<>();
        porId.values().forEach(r -> {
            String ref = SoftwareDesatualizado.MINIMA.equals(r.getTipo()) ? r.getVersaoMinima()
                    : SoftwareDesatualizado.RECENTE.equals(r.getTipo()) ? SoftwareDesatualizado.maior(versoes.getOrDefault(r.getId(), List.of()))
                    : null;
            if (ref != null) {
                referencias.put(r.getId(), ref);
            }
        });
        // uma linha por computador e regra
        record Avaliada(Bruta b, String situacao) {
        }
        Map<String, List<Avaliada>> grupos = new LinkedHashMap<>();
        for (Bruta b : brutas) {
            Long regraId = regraDoSoftware.get(b.softwareId());
            grupos.computeIfAbsent(b.ativoId() + "#" + regraId, k -> new ArrayList<>()).add(new Avaliada(b,
                    SoftwareDesatualizado.situacao(preparadas.get(regraId), b.versao(), referencias.get(regraId))));
        }
        List<Instalacao> l = new ArrayList<>(grupos.size());
        for (List<Avaliada> g : grupos.values()) {
            Long regraId = regraDoSoftware.get(g.get(0).b().softwareId());
            List<Avaliada> ruins = g.stream().filter(a -> a.situacao() != null).toList();
            List<Avaliada> base = ruins.isEmpty() ? g : ruins;
            List<String> vs = base.stream().map(a -> a.b().versao()).toList();
            // com problema, a pior versão; em dia, a maior
            String versao = ruins.isEmpty() ? SoftwareDesatualizado.maior(vs) : SoftwareDesatualizado.menor(vs);
            l.add(new Instalacao(g.get(0).b().ativoId(), base.stream().map(a -> nomeDoSoftware.get(a.b().softwareId())).distinct().toList(),
                    versao, porId.get(regraId), ruins.isEmpty() ? null : ruins.get(0).situacao(), referencias.get(regraId)));
        }
        return new Avaliacao(l, referencias, softwares);
    }

    /** Para o alerta do inventário: computador → os problemas em texto curto. Sem escopo (rotina do sistema). */
    public Map<Long, List<String>> problemasPorAtivo() {
        Map<Long, List<String>> m = new LinkedHashMap<>();
        for (Instalacao i : avaliar().instalacoes()) {
            if (i.situacao() != null) {
                m.computeIfAbsent(i.ativoId(), k -> new ArrayList<>()).add(texto(i));
            }
        }
        return m;
    }

    static String texto(Instalacao i) {
        String v = i.versao() == null || i.versao().isBlank() ? "" : " " + i.versao().strip();
        return SoftwareDesatualizado.SEM_SUPORTE.equals(i.situacao())
                ? i.regra().getNome() + v + " (sem suporte" + (i.regra().getMotivo() == null ? "" : ": " + i.regra().getMotivo()) + ")"
                : i.regra().getNome() + v + " (" + (SoftwareDesatualizado.MINIMA.equals(i.regra().getTipo()) ? "mínima " : "mais recente ")
                + i.referencia() + ")";
    }

    // ------------------------------------------------------------------ a tela

    /** Problemas nos computadores que quem consulta enxerga, com o resumo de cada regra (também as desligadas). */
    public SoftwareDesatualizadoVOs.Resultado resultado(Long deptId, Long regraId) {
        return montar(deptId, regraId, LISTA_MAXIMA);
    }

    public List<Planilha.Aba> planilha(Long deptId, Long regraId) {
        SoftwareDesatualizadoVOs.Resultado r = montar(deptId, regraId, Integer.MAX_VALUE);
        List<List<Object>> linhas = r.getItens().stream().<List<Object>>map(i -> Arrays.asList(i.getAtivo(), i.getUnidade(), i.getUsuario(),
                i.getSoftware(), i.getVersao(), SoftwareDesatualizado.SEM_SUPORTE.equals(i.getSituacao()) ? "Sem suporte" : "Desatualizado",
                i.getReferencia(), i.getRegra(), i.getMotivo())).toList();
        return List.of(new Planilha.Aba("Softwares desatualizados", List.of("Computador", "Unidade", "Usuário", "Software",
                "Versão instalada", "Situação", "Versão de referência", "Regra", "Motivo"), linhas));
    }

    private SoftwareDesatualizadoVOs.Resultado montar(Long deptId, Long regraId, int maximo) {
        LambdaQueryWrapperX<AtivoDO> q = new LambdaQueryWrapperX<>();
        q.eq(AtivoDO::getSituacao, "em_uso").in(AtivoDO::getTipo, AlertaInventarioService.COMPUTADORES).isNull(AtivoDO::getMescladoEm);
        if (deptId != null) {
            Set<Long> depts = new HashSet<>(List.of(deptId));
            deptApi.getChildDeptList(deptId).forEach(d -> depts.add(d.getId()));
            q.in(AtivoDO::getDeptId, depts);
        }
        // pelo mapper: o escopo de unidade de quem consulta vale
        Map<Long, AtivoDO> ativos = cmdbAtivoMapper.selectList(q).stream().collect(Collectors.toMap(AtivoDO::getId, a -> a));
        Avaliacao av = avaliar();
        SoftwareDesatualizadoVOs.Resultado r = new SoftwareDesatualizadoVOs.Resultado();
        r.setComputadores(ativos.size());
        Map<Long, int[]> contagem = new HashMap<>();
        List<Instalacao> problemas = new ArrayList<>();
        for (Instalacao i : av.instalacoes()) {
            if (!ativos.containsKey(i.ativoId())) {
                continue;
            }
            int[] c = contagem.computeIfAbsent(i.regra().getId(), k -> new int[2]);
            c[0]++;
            if (i.situacao() != null) {
                c[1]++;
                if (regraId == null || regraId.equals(i.regra().getId())) {
                    problemas.add(i);
                }
            }
        }
        r.setProblemas(problemas.size());
        r.setComputadoresComProblema((int) problemas.stream().map(Instalacao::ativoId).distinct().count());
        Map<Long, String> unidades = unidadeRedeService.unidadeDe(ativos.values().stream().map(AtivoDO::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        problemas.sort(Comparator.comparing((Instalacao i) -> ativos.get(i.ativoId()).getNome(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(i -> i.regra().getNome()));
        r.setCortado(problemas.size() > maximo);
        problemas.stream().limit(maximo).forEach(i -> {
            AtivoDO a = ativos.get(i.ativoId());
            SoftwareDesatualizadoVOs.Item it = new SoftwareDesatualizadoVOs.Item();
            it.setAtivoId(a.getId());
            it.setAtivo(a.getNome());
            it.setUnidade(a.getDeptId() == null ? null : unidades.get(a.getDeptId()));
            it.setUsuario(a.getUsuarioLogin());
            it.setRegraId(i.regra().getId());
            it.setRegra(i.regra().getNome());
            it.setSoftware(nomes(i.softwares()));
            it.setVersao(i.versao());
            it.setSituacao(i.situacao());
            it.setReferencia(i.referencia());
            it.setMotivo(i.regra().getMotivo());
            r.getItens().add(it);
        });
        for (SoftwareRegraDO x : cmdbSoftwareRegraMapper.selectList(new LambdaQueryWrapperX<SoftwareRegraDO>().orderByAsc(SoftwareRegraDO::getNome))) {
            SoftwareDesatualizadoVOs.Regra vo = converter(x);
            int[] c = contagem.getOrDefault(x.getId(), new int[2]);
            vo.setInstalacoes(c[0]);
            vo.setProblemas(c[1]);
            vo.setReferencia(av.referencias().getOrDefault(x.getId(),
                    SoftwareDesatualizado.MINIMA.equals(x.getTipo()) ? x.getVersaoMinima() : null));
            vo.setSoftwares(av.softwares().getOrDefault(x.getId(), List.of()).stream().distinct().sorted().limit(8).toList());
            r.getRegras().add(vo);
        }
        return r;
    }

    // ------------------------------------------------------------------ regras

    public Long salvar(SoftwareDesatualizadoVOs.Regra req, Long userId) {
        String erro = SoftwareDesatualizado.erro(req.getNome(), req.getTipo(), req.getPadrao(), req.getVersaoMinima(),
                SoftwareDesatualizado.RECENTE.equals(req.getTipo()) ? req.getTolerancia() : 0);
        if (erro != null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, erro);
        }
        boolean minima = SoftwareDesatualizado.MINIMA.equals(req.getTipo());
        boolean recente = SoftwareDesatualizado.RECENTE.equals(req.getTipo());
        SoftwareRegraDO r = SoftwareRegraDO.builder().id(req.getId()).nome(req.getNome().strip()).padrao(req.getPadrao().strip())
                .excluir(vazioNulo(req.getExcluir())).tipo(req.getTipo()).versaoMinima(minima ? req.getVersaoMinima().strip() : null)
                .tolerancia(recente ? req.getTolerancia() : 0).motivo(vazioNulo(req.getMotivo()))
                .ativo(!Boolean.FALSE.equals(req.getAtivo())).build();
        if (req.getId() == null) {
            cmdbSoftwareRegraMapper.insert(r);
        } else {
            if (cmdbSoftwareRegraMapper.selectById(req.getId()) == null) {
                throw exception(REGRA_SOFTWARE_INVALIDA, "regra não encontrada");
            }
            cmdbSoftwareRegraMapper.updateById(r);
            // campos que ficaram vazios também precisam ir para o banco
            cmdbSoftwareRegraMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SoftwareRegraDO>()
                    .eq(SoftwareRegraDO::getId, r.getId()).set(SoftwareRegraDO::getExcluir, r.getExcluir())
                    .set(SoftwareRegraDO::getVersaoMinima, r.getVersaoMinima()).set(SoftwareRegraDO::getMotivo, r.getMotivo()));
        }
        auditoriaService.registrar("inventario.regra_software", userId, null, Map.of("regra", r.getId(), "nome", r.getNome(), "tipo", r.getTipo()));
        return r.getId();
    }

    public void excluir(Long id, Long userId) {
        SoftwareRegraDO r = cmdbSoftwareRegraMapper.selectById(id);
        if (r == null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "regra não encontrada");
        }
        cmdbSoftwareRegraMapper.deleteById(id);
        auditoriaService.registrar("inventario.regra_software_excluida", userId, null, Map.of("regra", id, "nome", r.getNome()));
    }

    /** Até três nomes do catálogo e quantos mais. */
    static String nomes(List<String> l) {
        String s = String.join("; ", l.subList(0, Math.min(3, l.size())));
        return l.size() > 3 ? s + " e mais " + (l.size() - 3) : s;
    }

    private static SoftwareDesatualizadoVOs.Regra converter(SoftwareRegraDO x) {
        SoftwareDesatualizadoVOs.Regra vo = new SoftwareDesatualizadoVOs.Regra();
        vo.setId(x.getId());
        vo.setNome(x.getNome());
        vo.setPadrao(x.getPadrao());
        vo.setExcluir(x.getExcluir());
        vo.setTipo(x.getTipo());
        vo.setVersaoMinima(x.getVersaoMinima());
        vo.setTolerancia(x.getTolerancia());
        vo.setMotivo(x.getMotivo());
        vo.setAtivo(x.getAtivo());
        return vo;
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

}
