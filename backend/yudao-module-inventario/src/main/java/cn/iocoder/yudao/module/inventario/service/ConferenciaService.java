package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.CONFERENCIA_INVALIDA;

/**
 * Conferência de patrimônio: o técnico vai à unidade (pelo celular) e confere os equipamentos que o inventário diz que
 * estão lá. Ao iniciar, os equipamentos da unidade (com os subsetores, fora os baixados) viram itens "pendente"; ler o
 * patrimônio ou a série marca o item como encontrado, ou registra o que é de outra unidade ou não está cadastrado.
 * Ao concluir, o que ficou pendente vira "não encontrado". Os ativos passam pelo mapper (escopo de unidade).
 */
@Service
public class ConferenciaService {

    static final Set<String> RESULTADOS_MARCAVEIS = Set.of("pendente", "encontrado", "nao_encontrado");
    static final Map<String, String> ROTULOS = Map.of("pendente", "Pendente", "encontrado", "Encontrado",
            "nao_encontrado", "Não encontrado", "de_outra_unidade", "Achado aqui, cadastrado em outra unidade",
            "nao_cadastrado", "Achado aqui, não cadastrado");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private AtivoService ativoService;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private AuditoriaService auditoriaService;

    @Data
    public static class Resumo {
        private Long id;
        private Long deptId;
        private String unidade;
        private LocalDateTime iniciadaEm;
        private Long iniciadaPorId;
        private String iniciadaPor;
        private LocalDateTime concluidaEm;
        private Long concluidaPorId;
        private String concluidaPor;
        private String observacao;
        /** resultado → quantidade */
        private Map<String, Long> contagens = new LinkedHashMap<>();
    }

    @Data
    public static class Item {
        private Long id;
        private Long ativoId;
        private boolean esperado;
        private String resultado;
        private String lido;
        private String observacao;
        private String quem;
        private LocalDateTime quando;
        // do ativo
        private String nome;
        private String tipo;
        private String patrimonio;
        private String numeroSerie;
        private String modelo;
        private String usuario;
        private String localizacao;
        /** Para "de outra unidade": onde ele está cadastrado */
        private String unidadeCadastrada;
    }

    @Data
    public static class Detalhe {
        private Resumo conferencia;
        private List<Item> itens = new ArrayList<>();
    }

    /** O que aconteceu ao ler um código */
    @Data
    public static class Leitura {
        /** encontrado | ja_conferido | de_outra_unidade | nao_cadastrado */
        private String situacao;
        private Item item;
    }

    // ======================================================================================= consulta

    public List<Resumo> listar() {
        List<Resumo> l = jdbcTemplate.query("""
                SELECT c.*, (SELECT count(*) FROM cmdb.conferencia_item i WHERE i.conferencia_id = c.id) AS itens
                FROM cmdb.conferencia c ORDER BY c.concluida_em IS NOT NULL, c.iniciada_em DESC LIMIT 100
                """, (rs, i) -> resumo(rs));
        contar(l);
        nomesPessoas(l);
        // só as unidades que quem consulta enxerga: a conferência é da unidade (escopo pelos ativos)
        Set<Long> visiveis = deptsVisiveis();
        return visiveis == null ? l : l.stream().filter(r -> visiveis.contains(r.getDeptId())).toList();
    }

    public Detalhe detalhe(Long id) {
        Resumo r = obter(id);
        Detalhe d = new Detalhe();
        d.setConferencia(r);
        record Linha(long id, Long ativoId, boolean esperado, String resultado, String lido, String obs, Long userId, LocalDateTime quando) {
        }
        List<Linha> linhas = jdbcTemplate.query("SELECT * FROM cmdb.conferencia_item WHERE conferencia_id = ? ORDER BY id", (rs, i) -> {
            long a = rs.getLong("ativo_id");
            Long ativo = rs.wasNull() ? null : a;
            long u = rs.getLong("user_id");
            Long user = rs.wasNull() ? null : u;
            Timestamp q = rs.getTimestamp("quando");
            return new Linha(rs.getLong("id"), ativo, rs.getBoolean("esperado"), rs.getString("resultado"), rs.getString("lido"),
                    rs.getString("observacao"), user, q == null ? null : q.toLocalDateTime());
        }, id);
        Set<Long> ativoIds = linhas.stream().map(Linha::ativoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AtivoVOs.Resp> ativos = ativoIds.isEmpty() ? Map.of() : ativoService.converter(cmdbAtivoMapper.selectByIds(ativoIds))
                .stream().collect(Collectors.toMap(AtivoVOs.Resp::getId, a -> a));
        Map<Long, String> pessoas = pessoas(linhas.stream().map(Linha::userId).filter(Objects::nonNull).collect(Collectors.toSet()));
        for (Linha l : linhas) {
            Item it = new Item();
            it.setId(l.id());
            it.setAtivoId(l.ativoId());
            it.setEsperado(l.esperado());
            it.setResultado(l.resultado());
            it.setLido(l.lido());
            it.setObservacao(l.obs());
            it.setQuando(l.quando());
            it.setQuem(l.userId() == null ? null : pessoas.getOrDefault(l.userId(), "#" + l.userId()));
            AtivoVOs.Resp a = l.ativoId() == null ? null : ativos.get(l.ativoId());
            if (a != null) {
                it.setNome(a.getNome());
                it.setTipo(a.getTipo());
                it.setPatrimonio(a.getPatrimonio());
                it.setNumeroSerie(a.getNumeroSerie());
                it.setModelo(a.getModelo());
                it.setUsuario(a.getUsuarioNome() != null ? a.getUsuarioNome() : a.getUsuarioLogin());
                it.setLocalizacao(a.getLocalizacao());
                if (!l.esperado()) {
                    it.setUnidadeCadastrada(a.getDeptNome());
                }
            } else if (l.ativoId() != null) {
                it.setNome("#" + l.ativoId());
            }
            d.getItens().add(it);
        }
        return d;
    }

    // ======================================================================================= ações

    /** Abre a conferência da unidade (ou devolve a que já está aberta) com os equipamentos dela como pendentes. */
    @Transactional(rollbackFor = Exception.class)
    public Long iniciar(Long deptId, Long userId) {
        String unidade = unidadeRedeService.nomesUnidade().get(deptId);
        if (unidade == null) {
            throw exception(CONFERENCIA_INVALIDA, "escolha uma unidade cadastrada em Unidades e endereços");
        }
        List<Long> aberta = jdbcTemplate.queryForList("SELECT id FROM cmdb.conferencia WHERE dept_id = ? AND concluida_em IS NULL",
                Long.class, deptId);
        if (!aberta.isEmpty()) {
            return aberta.get(0);
        }
        AtivoVOs.PaginaReq req = new AtivoVOs.PaginaReq();
        req.setDeptId(deptId);
        req.setSituacao("nao_baixado");
        List<AtivoDO> ativos = ativoService.filtrar(req);
        Long id;
        try {
            id = jdbcTemplate.queryForObject("INSERT INTO cmdb.conferencia (dept_id, unidade, iniciada_por) VALUES (?, ?, ?) RETURNING id",
                    Long.class, deptId, unidade, userId);
        } catch (DuplicateKeyException e) {
            // outra pessoa abriu ao mesmo tempo: usa a dela
            return jdbcTemplate.queryForObject("SELECT id FROM cmdb.conferencia WHERE dept_id = ? AND concluida_em IS NULL", Long.class, deptId);
        }
        Long conferencia = id;
        jdbcTemplate.batchUpdate("INSERT INTO cmdb.conferencia_item (conferencia_id, ativo_id, esperado) VALUES (?, ?, true)",
                ativos.stream().map(a -> new Object[]{conferencia, a.getId()}).toList());
        auditoriaService.registrar("inventario.conferencia_iniciada", userId, null, Map.of("unidade", unidade, "equipamentos", ativos.size()));
        return id;
    }

    /** Marca um item à mão (encontrado, não encontrado, ou volta para pendente). */
    public void marcar(Long itemId, String resultado, String observacao, Long userId) {
        if (!RESULTADOS_MARCAVEIS.contains(resultado)) {
            throw exception(CONFERENCIA_INVALIDA, "resultado inválido");
        }
        Long conferencia = conferenciaDoItem(itemId);
        aberta(conferencia);
        Boolean esperado = jdbcTemplate.queryForObject("SELECT esperado FROM cmdb.conferencia_item WHERE id = ?", Boolean.class, itemId);
        if (!Boolean.TRUE.equals(esperado)) {
            throw exception(CONFERENCIA_INVALIDA, "este item foi lido na unidade; para desfazer, remova-o");
        }
        jdbcTemplate.update("UPDATE cmdb.conferencia_item SET resultado = ?, observacao = ?, user_id = ?, quando = ? WHERE id = ?",
                resultado, cortar(observacao, 500), "pendente".equals(resultado) ? null : userId,
                "pendente".equals(resultado) ? null : Timestamp.valueOf(LocalDateTime.now()), itemId);
    }

    /** Remove um item lido por engano (os que estavam na unidade não saem: marque-os). */
    public void removerItem(Long itemId) {
        Long conferencia = conferenciaDoItem(itemId);
        aberta(conferencia);
        if (jdbcTemplate.update("DELETE FROM cmdb.conferencia_item WHERE id = ? AND esperado = false", itemId) == 0) {
            throw exception(CONFERENCIA_INVALIDA, "só sai da lista o que foi lido na unidade sem estar cadastrado nela");
        }
    }

    /**
     * Patrimônio, número de série ou nome lido (digitado ou pelo código de barras). Acha primeiro entre os equipamentos
     * da unidade; senão, em qualquer unidade (de outra unidade); senão registra como não cadastrado.
     */
    @Transactional(rollbackFor = Exception.class)
    public Leitura ler(Long conferenciaId, String codigo, Long userId) {
        aberta(conferenciaId);
        String lido = codigo == null ? "" : codigo.trim();
        if (lido.isEmpty() || lido.length() > 100) {
            throw exception(CONFERENCIA_INVALIDA, "informe o patrimônio, a série ou o nome (até 100 caracteres)");
        }
        String chave = ConsistenciaInventarioService.chavePatrimonio(lido);
        Leitura res = new Leitura();
        // 1. entre os itens da conferência
        Map<Long, Long> itemPorAtivo = new HashMap<>();
        Map<Long, String> resultadoPorItem = new HashMap<>();
        jdbcTemplate.query("SELECT id, ativo_id, resultado FROM cmdb.conferencia_item WHERE conferencia_id = ? AND ativo_id IS NOT NULL",
                (RowCallbackHandler) rs -> {
                    itemPorAtivo.put(rs.getLong("ativo_id"), rs.getLong("id"));
                    resultadoPorItem.put(rs.getLong("id"), rs.getString("resultado"));
                }, conferenciaId);
        AtivoDO achado = procurar(itemPorAtivo.keySet(), lido, chave);
        if (achado != null) {
            Long itemId = itemPorAtivo.get(achado.getId());
            String atual = resultadoPorItem.get(itemId);
            if ("pendente".equals(atual) || "nao_encontrado".equals(atual)) {
                jdbcTemplate.update("UPDATE cmdb.conferencia_item SET resultado = 'encontrado', lido = ?, user_id = ?, quando = ? WHERE id = ?",
                        lido, userId, Timestamp.valueOf(LocalDateTime.now()), itemId);
                res.setSituacao("encontrado");
            } else {
                res.setSituacao("ja_conferido");
            }
            res.setItem(item(conferenciaId, itemId));
            return res;
        }
        // 2. em qualquer unidade (o mapper aplica o escopo de quem confere)
        achado = procurar(null, lido, chave);
        Long itemId;
        if (achado != null) {
            itemId = jdbcTemplate.queryForObject("""
                    INSERT INTO cmdb.conferencia_item (conferencia_id, ativo_id, esperado, resultado, lido, user_id, quando)
                    VALUES (?, ?, false, 'de_outra_unidade', ?, ?, ?) RETURNING id
                    """, Long.class, conferenciaId, achado.getId(), lido, userId, Timestamp.valueOf(LocalDateTime.now()));
            res.setSituacao("de_outra_unidade");
        } else {
            itemId = jdbcTemplate.queryForObject("""
                    INSERT INTO cmdb.conferencia_item (conferencia_id, esperado, resultado, lido, user_id, quando)
                    VALUES (?, false, 'nao_cadastrado', ?, ?, ?) RETURNING id
                    """, Long.class, conferenciaId, lido, userId, Timestamp.valueOf(LocalDateTime.now()));
            res.setSituacao("nao_cadastrado");
        }
        res.setItem(item(conferenciaId, itemId));
        return res;
    }

    /** Conclui: o que ficou pendente vira "não encontrado". */
    @Transactional(rollbackFor = Exception.class)
    public void concluir(Long id, String observacao, Long userId) {
        Resumo r = aberta(id);
        int pendentes = jdbcTemplate.update("UPDATE cmdb.conferencia_item SET resultado = 'nao_encontrado', user_id = ?, quando = ?"
                + " WHERE conferencia_id = ? AND resultado = 'pendente'", userId, Timestamp.valueOf(LocalDateTime.now()), id);
        jdbcTemplate.update("UPDATE cmdb.conferencia SET concluida_em = ?, concluida_por = ?, observacao = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now()), userId, cortar(observacao, 500), id);
        auditoriaService.registrar("inventario.conferencia_concluida", userId, null,
                Map.of("unidade", r.getUnidade(), "nao_encontrados_ao_concluir", pendentes));
    }

    /** Desiste de uma conferência aberta (apaga ela e os itens). */
    public void excluir(Long id, Long userId) {
        Resumo r = aberta(id);
        jdbcTemplate.update("DELETE FROM cmdb.conferencia WHERE id = ?", id);
        auditoriaService.registrar("inventario.conferencia_excluida", userId, null, Map.of("unidade", r.getUnidade()));
    }

    public List<Planilha.Aba> exportar(Long id, Long userId) {
        Detalhe d = detalhe(id);
        List<List<Object>> linhas = d.getItens().stream().<List<Object>>map(i -> Arrays.asList(ROTULOS.getOrDefault(i.getResultado(), i.getResultado()),
                i.getNome(), i.getPatrimonio(), i.getNumeroSerie(), i.getModelo(), i.getUsuario(), i.getLocalizacao(), i.getLido(),
                i.getUnidadeCadastrada(), i.getObservacao(), i.getQuem(), i.getQuando())).collect(Collectors.toList());
        auditoriaService.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "inventario_conferencia",
                "unidade", d.getConferencia().getUnidade(), "linhas", linhas.size()));
        return List.of(new Planilha.Aba("Conferência", List.of("Resultado", "Equipamento", "Patrimônio", "Série", "Modelo", "Usuário",
                "Localização", "Lido", "Cadastrado em", "Observação", "Quem", "Quando"), linhas));
    }

    // ======================================================================================= apoio

    /** Ativo pelo patrimônio (sem espaços, zeros à esquerda e caixa), pela série ou pelo nome; {@code entre} limita os ids. */
    private AtivoDO procurar(Set<Long> entre, String lido, String chave) {
        if (entre != null && entre.isEmpty()) {
            return null;
        }
        LambdaQueryWrapperX<AtivoDO> q = new LambdaQueryWrapperX<AtivoDO>().inIfPresent(AtivoDO::getId, entre);
        q.and(w -> w.apply("regexp_replace(upper(regexp_replace(patrimonio, '\\s', '', 'g')), '^0+(?=.)', '') = {0}", chave)
                .or().apply("upper(numero_serie) = upper({0})", lido).or().apply("upper(nome) = upper({0})", lido));
        // o patrimônio vale mais que a série e o nome; entre iguais, o que não está baixado
        List<AtivoDO> l = cmdbAtivoMapper.selectList(q.last("LIMIT 20"));
        return l.stream().min(Comparator.comparing((AtivoDO a) -> a.getPatrimonio() != null
                        && chave.equals(ConsistenciaInventarioService.chavePatrimonio(a.getPatrimonio())) ? 0 : 1)
                .thenComparing(a -> "baixado".equals(a.getSituacao()) ? 1 : 0)).orElse(null);
    }

    private Item item(Long conferenciaId, Long itemId) {
        return detalhe(conferenciaId).getItens().stream().filter(i -> i.getId().equals(itemId)).findFirst().orElse(null);
    }

    private Long conferenciaDoItem(Long itemId) {
        List<Long> l = jdbcTemplate.queryForList("SELECT conferencia_id FROM cmdb.conferencia_item WHERE id = ?", Long.class, itemId);
        if (l.isEmpty()) {
            throw exception(CONFERENCIA_INVALIDA, "item não encontrado");
        }
        return l.get(0);
    }

    private Resumo obter(Long id) {
        List<Resumo> l = jdbcTemplate.query("SELECT c.*, 0 AS itens FROM cmdb.conferencia c WHERE c.id = ?", (rs, i) -> resumo(rs), id);
        if (l.isEmpty()) {
            throw exception(CONFERENCIA_INVALIDA, "não encontrada");
        }
        Set<Long> visiveis = deptsVisiveis();
        if (visiveis != null && !visiveis.contains(l.get(0).getDeptId())) {
            throw exception(CONFERENCIA_INVALIDA, "não encontrada");
        }
        contar(l);
        nomesPessoas(l);
        return l.get(0);
    }

    private Resumo aberta(Long id) {
        Resumo r = obter(id);
        if (r.getConcluidaEm() != null) {
            throw exception(CONFERENCIA_INVALIDA, "já foi concluída");
        }
        return r;
    }

    /**
     * Unidades (departamentos) cujos ativos quem consulta enxerga, ou nulo se enxerga todos. Usa o mesmo escopo dos ativos:
     * se o mapper devolve todos os departamentos com ativos, não há restrição.
     */
    private Set<Long> deptsVisiveis() {
        Set<Long> comEscopo = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().select(AtivoDO::getDeptId)
                .isNotNull(AtivoDO::getDeptId).groupBy(AtivoDO::getDeptId)).stream().map(AtivoDO::getDeptId).collect(Collectors.toSet());
        Set<Long> todos = new HashSet<>(jdbcTemplate.queryForList("SELECT DISTINCT dept_id FROM cmdb.ativo WHERE deleted = 0 AND dept_id IS NOT NULL",
                Long.class));
        if (comEscopo.containsAll(todos)) {
            return null;
        }
        // a unidade conta como visível se algum setor dela (ou ela mesma) é visível
        Set<Long> res = new HashSet<>(comEscopo);
        res.addAll(unidadeRedeService.deptDaUnidade(comEscopo).values());
        return res;
    }

    private static Resumo resumo(java.sql.ResultSet rs) throws java.sql.SQLException {
        Resumo r = new Resumo();
        r.setId(rs.getLong("id"));
        r.setDeptId(rs.getLong("dept_id"));
        r.setUnidade(rs.getString("unidade"));
        r.setIniciadaEm(rs.getTimestamp("iniciada_em").toLocalDateTime());
        long ip = rs.getLong("iniciada_por");
        r.setIniciadaPorId(rs.wasNull() ? null : ip);
        Timestamp c = rs.getTimestamp("concluida_em");
        r.setConcluidaEm(c == null ? null : c.toLocalDateTime());
        long cp = rs.getLong("concluida_por");
        r.setConcluidaPorId(rs.wasNull() ? null : cp);
        r.setObservacao(rs.getString("observacao"));
        return r;
    }

    private void contar(List<Resumo> l) {
        if (l.isEmpty()) {
            return;
        }
        Map<Long, Resumo> porId = l.stream().collect(Collectors.toMap(Resumo::getId, r -> r));
        jdbcTemplate.query("SELECT conferencia_id, resultado, count(*) AS n FROM cmdb.conferencia_item WHERE conferencia_id = ANY (?)"
                        + " GROUP BY conferencia_id, resultado",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", porId.keySet().toArray())),
                (RowCallbackHandler) rs -> porId.get(rs.getLong("conferencia_id")).getContagens().put(rs.getString("resultado"), rs.getLong("n")));
    }

    private void nomesPessoas(List<Resumo> l) {
        Set<Long> ids = new HashSet<>();
        for (Resumo r : l) {
            Optional.ofNullable(r.getIniciadaPorId()).ifPresent(ids::add);
            Optional.ofNullable(r.getConcluidaPorId()).ifPresent(ids::add);
        }
        Map<Long, String> p = pessoas(ids);
        for (Resumo r : l) {
            r.setIniciadaPor(r.getIniciadaPorId() == null ? null : p.getOrDefault(r.getIniciadaPorId(), "#" + r.getIniciadaPorId()));
            r.setConcluidaPor(r.getConcluidaPorId() == null ? null : p.getOrDefault(r.getConcluidaPorId(), "#" + r.getConcluidaPorId()));
        }
    }

    private Map<Long, String> pessoas(Set<Long> ids) {
        return ids.isEmpty() ? Map.of() : adminUserMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, AdminUserDO::getNickname));
    }

    private static String cortar(String s, int max) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

}
