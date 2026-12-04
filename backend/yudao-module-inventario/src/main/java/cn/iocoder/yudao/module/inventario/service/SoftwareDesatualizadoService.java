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
    @Resource
    private cn.iocoder.yudao.module.inventario.dal.mysql.CmdbSoftwareExcecaoMapper cmdbSoftwareExcecaoMapper;
    @Resource
    private cn.iocoder.yudao.module.inventario.dal.mysql.CmdbPacoteMapper cmdbPacoteMapper;
    @Resource
    private PacoteService pacoteService;

    /**
     * Um computador diante de uma regra, já avaliado (situação nula = em dia). Vários itens do catálogo podem cair na mesma
     * regra (o Office 2016 aparece em uns dez componentes): viram uma linha só, com a pior versão.
     */
    record Instalacao(Long ativoId, List<String> softwares, String versao, SoftwareRegraDO regra, String situacao, String referencia,
                      String aceite) {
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
        record Bruta(Long ativoId, Long softwareId, String versao, Long deptId) {
        }
        List<Bruta> brutas = new ArrayList<>();
        jdbcTemplate.query("""
                        SELECT x.ativo_id, x.software_id, x.versao, a.dept_id FROM cmdb.ativo_software x
                        JOIN cmdb.ativo a ON a.id = x.ativo_id AND a.deleted = 0 AND a.situacao = 'em_uso' AND a.mesclado_em IS NULL
                         AND a.tipo = ANY (?)
                        WHERE x.deleted = 0 AND x.software_id = ANY (?)
                        """,
                ps -> {
                    ps.setArray(1, ps.getConnection().createArrayOf("varchar", AlertaInventarioService.COMPUTADORES.toArray()));
                    ps.setArray(2, ps.getConnection().createArrayOf("bigint", regraDoSoftware.keySet().toArray()));
                },
                (RowCallbackHandler) rs -> {
                    long dept = rs.getLong("dept_id");
                    brutas.add(new Bruta(rs.getLong("ativo_id"), rs.getLong("software_id"), rs.getString("versao"), rs.wasNull() ? null : dept));
                });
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
        Map<Long, List<Excecao>> excecoes = excecoesVigentes();
        List<Instalacao> l = new ArrayList<>(grupos.size());
        for (List<Avaliada> g : grupos.values()) {
            Long regraId = regraDoSoftware.get(g.get(0).b().softwareId());
            List<Avaliada> ruins = g.stream().filter(a -> a.situacao() != null).toList();
            List<Avaliada> base = ruins.isEmpty() ? g : ruins;
            List<String> vs = base.stream().map(a -> a.b().versao()).toList();
            // com problema, a pior versão; em dia, a maior
            String versao = ruins.isEmpty() ? SoftwareDesatualizado.maior(vs) : SoftwareDesatualizado.menor(vs);
            Bruta b0 = g.get(0).b();
            String aceite = ruins.isEmpty() ? null : excecoes.getOrDefault(regraId, List.of()).stream()
                    .filter(e -> e.cobre(b0.ativoId(), b0.deptId())).map(Excecao::texto).findFirst().orElse(null);
            l.add(new Instalacao(b0.ativoId(), base.stream().map(a -> nomeDoSoftware.get(a.b().softwareId())).distinct().toList(),
                    versao, porId.get(regraId), ruins.isEmpty() ? null : ruins.get(0).situacao(), referencias.get(regraId), aceite));
        }
        return new Avaliacao(l, referencias, softwares);
    }

    /** Exceção vigente, já com os setores que cobre (a unidade e os subsetores). */
    record Excecao(Long ativoId, Set<Long> depts, String texto) {
        boolean cobre(Long ativo, Long dept) {
            return (ativoId != null && ativoId.equals(ativo)) || (dept != null && depts.contains(dept));
        }
    }

    /** Exceções que valem hoje, por regra. */
    private Map<Long, List<Excecao>> excecoesVigentes() {
        Map<Long, List<Excecao>> m = new HashMap<>();
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        for (var e : cmdbSoftwareExcecaoMapper.selectList(new LambdaQueryWrapperX<cn.iocoder.yudao.module.inventario.dal.dataobject.SoftwareExcecaoDO>()
                .ge(cn.iocoder.yudao.module.inventario.dal.dataobject.SoftwareExcecaoDO::getValidoAte, java.time.LocalDate.now()))) {
            Set<Long> depts = new HashSet<>();
            if (e.getDeptId() != null) {
                depts.add(e.getDeptId());
                deptApi.getChildDeptList(e.getDeptId()).forEach(d -> depts.add(d.getId()));
            }
            m.computeIfAbsent(e.getRegraId(), k -> new ArrayList<>()).add(new Excecao(e.getAtivoId(), depts,
                    "Aceito até " + e.getValidoAte().format(f) + ": " + e.getMotivo() + " (" + e.getResponsavel() + ")"));
        }
        return m;
    }

    /**
     * Para os alertas do inventário: computador → os problemas em texto curto. Sem escopo (rotina do sistema).
     *
     * @param suspeitos true = só os suspeitos (alerta próprio); false = desatualizados e sem suporte
     */
    public Map<Long, List<String>> problemasPorAtivo(boolean suspeitos) {
        Map<Long, List<String>> m = new LinkedHashMap<>();
        for (Instalacao i : avaliar().instalacoes()) {
            if (i.situacao() != null && i.aceite() == null && suspeitos == SoftwareDesatualizado.SUSPEITO.equals(i.situacao())) {
                m.computeIfAbsent(i.ativoId(), k -> new ArrayList<>()).add(texto(i));
            }
        }
        return m;
    }

    static String texto(Instalacao i) {
        String v = i.versao() == null || i.versao().isBlank() ? "" : " " + i.versao().strip();
        if (SoftwareDesatualizado.SUSPEITO.equals(i.situacao())) {
            return i.regra().getNome() + v + (i.regra().getMotivo() == null ? "" : " (" + i.regra().getMotivo() + ")");
        }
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
                i.getSoftware(), i.getVersao(), rotuloSituacao(i.getSituacao()),
                i.getReferencia(), i.getRegra(), i.getMotivo(), i.getAceite())).toList();
        return List.of(new Planilha.Aba("Softwares desatualizados", List.of("Computador", "Unidade", "Usuário", "Software",
                "Versão instalada", "Situação", "Versão de referência", "Regra", "Motivo", "Exceção"), linhas));
    }

    private SoftwareDesatualizadoVOs.Resultado montar(Long deptId, Long regraId, int maximo) {
        Map<Long, AtivoDO> ativos = ativosVisiveis(deptId);
        Avaliacao av = avaliar();
        SoftwareDesatualizadoVOs.Resultado r = new SoftwareDesatualizadoVOs.Resultado();
        r.setComputadores(ativos.size());
        Map<Long, int[]> contagem = new HashMap<>();
        List<Instalacao> problemas = new ArrayList<>();
        List<Instalacao> aceitos = new ArrayList<>();
        for (Instalacao i : av.instalacoes()) {
            if (!ativos.containsKey(i.ativoId())) {
                continue;
            }
            int[] c = contagem.computeIfAbsent(i.regra().getId(), k -> new int[2]);
            c[0]++;
            if (i.situacao() != null) {
                boolean daRegra = regraId == null || regraId.equals(i.regra().getId());
                if (i.aceite() != null) {
                    if (daRegra) {
                        aceitos.add(i);
                    }
                } else {
                    c[1]++;
                    if (daRegra) {
                        problemas.add(i);
                    }
                }
            }
        }
        r.setProblemas(problemas.size());
        r.setAceitos(aceitos.size());
        r.setComputadoresComProblema((int) problemas.stream().map(Instalacao::ativoId).distinct().count());
        Map<Long, String> unidades = unidadeRedeService.unidadeDe(ativos.values().stream().map(AtivoDO::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        Comparator<Instalacao> ordem = Comparator.comparing((Instalacao i) -> ativos.get(i.ativoId()).getNome(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(i -> i.regra().getNome());
        problemas.sort(ordem);
        aceitos.sort(ordem);
        // os aceitos vêm no fim, marcados
        List<Instalacao> lista = new ArrayList<>(problemas);
        lista.addAll(aceitos);
        r.setCortado(lista.size() > maximo);
        lista.stream().limit(maximo).forEach(i -> {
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
            it.setDeptId(a.getDeptId());
            it.setAceite(i.aceite());
            r.getItens().add(it);
        });
        List<SoftwareRegraDO> todas = cmdbSoftwareRegraMapper.selectList(new LambdaQueryWrapperX<SoftwareRegraDO>().orderByAsc(SoftwareRegraDO::getNome));
        Map<Long, String> pacotes = new HashMap<>();
        Set<Long> idsPacotes = todas.stream().map(SoftwareRegraDO::getPacoteRemocaoId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (!idsPacotes.isEmpty()) {
            cmdbPacoteMapper.selectByIds(idsPacotes).forEach(p -> pacotes.put(p.getId(), p.getNome()));
        }
        for (SoftwareRegraDO x : todas) {
            SoftwareDesatualizadoVOs.Regra vo = converter(x);
            vo.setPacoteRemocao(x.getPacoteRemocaoId() == null ? null : pacotes.get(x.getPacoteRemocaoId()));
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

    // ------------------------------------------------------------------ remoção pelo pacote do OCS

    /**
     * Pede o pacote de remoção da regra para os computadores com o problema (sem exceção) que quem pede enxerga, na
     * unidade escolhida. Quem cuida da fila, da execução e do resultado é o módulo de Pacotes; o alerta se encerra
     * quando o próximo inventário mostrar o programa removido.
     */
    public cn.iocoder.yudao.module.inventario.controller.admin.vo.PacoteVOs.Resultado remover(Long regraId, Long deptId, Long userId) {
        SoftwareRegraDO regra = cmdbSoftwareRegraMapper.selectById(regraId);
        if (regra == null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "regra não encontrada");
        }
        if (regra.getPacoteRemocaoId() == null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "escolha na regra o pacote que remove o programa (Inventário → Pacotes)");
        }
        Map<Long, AtivoDO> ativos = ativosVisiveis(deptId);
        List<Long> alvos = avaliar().instalacoes().stream().filter(i -> i.regra().getId().equals(regraId) && i.situacao() != null
                && i.aceite() == null && ativos.containsKey(i.ativoId())).map(Instalacao::ativoId).distinct().toList();
        if (alvos.isEmpty()) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "nenhum computador com o programa");
        }
        var req = new cn.iocoder.yudao.module.inventario.controller.admin.vo.PacoteVOs.ImplantarReq();
        req.setPacoteId(regra.getPacoteRemocaoId());
        req.setAtivoIds(alvos);
        return pacoteService.implantar(req, userId);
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
                .tolerancia(recente ? req.getTolerancia() : 0).motivo(vazioNulo(req.getMotivo())).pacoteRemocaoId(req.getPacoteRemocaoId())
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
                    .set(SoftwareRegraDO::getVersaoMinima, r.getVersaoMinima()).set(SoftwareRegraDO::getMotivo, r.getMotivo())
                    .set(SoftwareRegraDO::getPacoteRemocaoId, r.getPacoteRemocaoId()));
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

    static String rotuloSituacao(String s) {
        return SoftwareDesatualizado.SUSPEITO.equals(s) ? "Suspeito ou não autorizado"
                : SoftwareDesatualizado.SEM_SUPORTE.equals(s) ? "Sem suporte" : "Desatualizado";
    }

    // ------------------------------------------------------------------ instalados recentemente

    /**
     * Softwares que apareceram pela primeira vez nos computadores em uso nos últimos {@code dias} (troca de versão não
     * conta; computador cadastrado no período também não, porque tudo nele seria "novo"). Os suspeitos vêm primeiro,
     * depois os que surgiram em mais máquinas: instalação em massa ou algo se espalhando.
     */
    public List<SoftwareDesatualizadoVOs.Recente> recentes(Long deptId, int dias) {
        int d = Math.max(1, Math.min(dias, 90));
        Map<Long, AtivoDO> ativos = ativosVisiveis(deptId);
        if (ativos.isEmpty()) {
            return List.of();
        }
        java.sql.Timestamp desde = java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusDays(d));
        record Linha(long ativoId, long softwareId, java.time.LocalDateTime primeira) {
        }
        List<Linha> linhas = new ArrayList<>();
        // a primeira vez do software na máquina, contando as versões já trocadas (exclusão lógica)
        jdbcTemplate.query("SELECT p.ativo_id, p.software_id, p.primeira FROM ("
                        + " SELECT x.ativo_id, x.software_id, min(x.create_time) AS primeira FROM cmdb.ativo_software x"
                        + " WHERE x.ativo_id = ANY (?) GROUP BY x.ativo_id, x.software_id) p"
                        + " JOIN cmdb.ativo a ON a.id = p.ativo_id AND a.create_time < ?"
                        + " WHERE p.primeira >= ? AND EXISTS (SELECT 1 FROM cmdb.ativo_software y"
                        + " WHERE y.ativo_id = p.ativo_id AND y.software_id = p.software_id AND y.deleted = 0)",
                ps -> {
                    ps.setArray(1, ps.getConnection().createArrayOf("bigint", ativos.keySet().toArray()));
                    ps.setTimestamp(2, desde);
                    ps.setTimestamp(3, desde);
                },
                (RowCallbackHandler) rs -> linhas.add(new Linha(rs.getLong(1), rs.getLong(2), rs.getTimestamp(3).toLocalDateTime())));
        if (linhas.isEmpty()) {
            return List.of();
        }
        Map<Long, String[]> nomes = new HashMap<>();
        jdbcTemplate.query("SELECT id, nome, editora FROM cmdb.software WHERE id = ANY (?)",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", linhas.stream().map(Linha::softwareId).distinct().toArray())),
                (RowCallbackHandler) rs -> nomes.put(rs.getLong(1), new String[]{rs.getString(2), rs.getString(3)}));
        // a regra que já pega o software (suspeito, sem suporte...)
        List<SoftwareDesatualizado.Regra> preparadas = new ArrayList<>();
        Map<Long, SoftwareRegraDO> regras = new LinkedHashMap<>();
        cmdbSoftwareRegraMapper.selectList(new LambdaQueryWrapperX<SoftwareRegraDO>().eq(SoftwareRegraDO::getAtivo, true)
                .orderByAsc(SoftwareRegraDO::getId)).forEach(g -> {
            regras.put(g.getId(), g);
            preparadas.add(SoftwareDesatualizado.Regra.de(g.getId(), g.getTipo(), g.getPadrao(), g.getExcluir(), g.getVersaoMinima(),
                    g.getTolerancia()));
        });
        List<SoftwareDesatualizadoVOs.Recente> r = new ArrayList<>();
        linhas.stream().collect(Collectors.groupingBy(Linha::softwareId)).forEach((sw, l) -> {
            String[] n = nomes.getOrDefault(sw, new String[]{"#" + sw, null});
            SoftwareDesatualizadoVOs.Recente x = new SoftwareDesatualizadoVOs.Recente();
            x.setSoftwareId(sw);
            x.setSoftware(n[0]);
            x.setEditora(n[1]);
            x.setMaquinas((int) l.stream().map(Linha::ativoId).distinct().count());
            x.setPrimeiraVez(l.stream().map(Linha::primeira).min(Comparator.naturalOrder()).orElse(null));
            x.setUltimaVez(l.stream().map(Linha::primeira).max(Comparator.naturalOrder()).orElse(null));
            x.setExemplos(l.stream().map(y -> ativos.get(y.ativoId()).getNome()).distinct().sorted().limit(5).toList());
            preparadas.stream().filter(g -> g.casa(n[0])).findFirst().ifPresent(g -> {
                x.setRegra(regras.get(g.id()).getNome());
                x.setRegraTipo(g.tipo());
            });
            r.add(x);
        });
        r.sort(Comparator.comparing((SoftwareDesatualizadoVOs.Recente x) -> !SoftwareDesatualizado.SUSPEITO.equals(x.getRegraTipo()))
                .thenComparing(SoftwareDesatualizadoVOs.Recente::getMaquinas, Comparator.reverseOrder())
                .thenComparing(SoftwareDesatualizadoVOs.Recente::getSoftware, String.CASE_INSENSITIVE_ORDER));
        return r.stream().limit(300).toList();
    }

    /** Computadores em uso que quem consulta enxerga (escopo de unidade pelo mapper), da unidade pedida. */
    Map<Long, AtivoDO> ativosVisiveis(Long deptId) {
        LambdaQueryWrapperX<AtivoDO> q = new LambdaQueryWrapperX<>();
        q.eq(AtivoDO::getSituacao, "em_uso").in(AtivoDO::getTipo, AlertaInventarioService.COMPUTADORES).isNull(AtivoDO::getMescladoEm);
        if (deptId != null) {
            Set<Long> depts = new HashSet<>(List.of(deptId));
            deptApi.getChildDeptList(deptId).forEach(x -> depts.add(x.getId()));
            q.in(AtivoDO::getDeptId, depts);
        }
        return cmdbAtivoMapper.selectList(q).stream().collect(Collectors.toMap(AtivoDO::getId, a -> a));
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
        vo.setPacoteRemocaoId(x.getPacoteRemocaoId());
        return vo;
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

}
