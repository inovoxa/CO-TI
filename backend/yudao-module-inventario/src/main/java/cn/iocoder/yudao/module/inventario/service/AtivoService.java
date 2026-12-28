package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.config.InventarioProperties;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.*;
import cn.iocoder.yudao.module.inventario.dal.mysql.*;
import cn.iocoder.yudao.module.inventario.dominio.Normalizacao;
import cn.iocoder.yudao.module.inventario.dominio.SnmpLeitura;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoMapper;
import cn.iocoder.yudao.module.itsm.service.ChamadoService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.*;

/**
 * Consulta e manutenção dos ativos pela equipe. As consultas respeitam o escopo de unidade do perfil (regra registrada
 * em {@code InventarioConfiguration}).
 */
@Service
public class AtivoService {

    static final Set<String> SITUACOES = Set.of("em_uso", "estoque", "manutencao", "baixado");
    static final Set<String> TIPOS = Set.of("desktop", "notebook", "servidor", "virtual", "impressora", "monitor", "rede", "telefone", "outro");

    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private InventarioProperties inventarioProperties;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbComponenteMapper cmdbComponenteMapper;
    @Resource
    private CmdbSoftwareMapper cmdbSoftwareMapper;
    @Resource
    private CmdbAtivoSoftwareMapper cmdbAtivoSoftwareMapper;
    @Resource
    private CmdbHistoricoMapper cmdbHistoricoMapper;
    @Resource
    private CmdbChamadoAtivoMapper cmdbChamadoAtivoMapper;
    @Resource
    private ChamadoMapper chamadoMapper;
    @Resource
    private ChamadoService chamadoService;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private DeptApi deptApi;
    @Resource
    private JdbcTemplate jdbcTemplate;

    // ======================================================================================= consulta

    public PageResult<AtivoVOs.Resp> pagina(AtivoVOs.PaginaReq req) {
        LambdaQueryWrapperX<AtivoDO> q = filtro(req);
        q.last(ordenacao(req.getOrdem(), req.getDirecao()));
        PageResult<AtivoDO> p = cmdbAtivoMapper.selectPage(req, q);
        return new PageResult<>(converter(p.getList()), p.getTotal());
    }

    /** Os ativos que passam nos filtros da tela (sem paginar nem converter): para contagens e resumos. */
    public List<AtivoDO> filtrar(AtivoVOs.PaginaReq req) {
        return cmdbAtivoMapper.selectList(filtro(req));
    }

    /** Os filtros da tela Ativos (e do assistente), sem ordenação. */
    LambdaQueryWrapperX<AtivoDO> filtro(AtivoVOs.PaginaReq req) {
        LambdaQueryWrapperX<AtivoDO> q = new LambdaQueryWrapperX<AtivoDO>()
                .eqIfPresent(AtivoDO::getTipo, "computador".equals(req.getTipo()) ? null : req.getTipo())
                .eqIfPresent(AtivoDO::getSituacao, "nao_baixado".equals(req.getSituacao()) ? null : req.getSituacao())
                .eqIfPresent(AtivoDO::getUsuarioId, req.getUsuarioId())
                .eqIfPresent(AtivoDO::getSoNome, vazio(req.getSistema()))
                .eqIfPresent(AtivoDO::getFabricante, vazio(req.getFabricante()))
                .eqIfPresent(AtivoDO::getModelo, vazio(req.getModelo()))
                .eqIfPresent(AtivoDO::getAntivirus, vazio(req.getAntivirus()))
                .eqIfPresent(AtivoDO::getOrigem, vazio(req.getOrigem()))
                .eqIfPresent(AtivoDO::getTag, vazio(req.getTag()))
                .eqIfPresent(AtivoDO::getDiscoTipo, "com_ssd".equals(req.getDiscoTipo()) ? null : vazio(req.getDiscoTipo()))
                .geIfPresent(AtivoDO::getMemoriaMb, req.getMemoriaMinGb() == null ? null : req.getMemoriaMinGb() * 1024 - 512)
                .leIfPresent(AtivoDO::getMemoriaMb, req.getMemoriaMaxGb() == null ? null : req.getMemoriaMaxGb() * 1024 + 512);
        if ("com_ssd".equals(req.getDiscoTipo())) {
            q.in(AtivoDO::getDiscoTipo, "ssd", "misto");
        }
        if ("computador".equals(req.getTipo())) {
            q.in(AtivoDO::getTipo, "desktop", "notebook");
        }
        if ("nao_baixado".equals(req.getSituacao())) {
            q.ne(AtivoDO::getSituacao, "baixado");
        }
        if (Boolean.TRUE.equals(req.getSemTelefones()) && req.getTipo() == null) {
            q.notIn(AtivoDO::getTipo, TIPOS_COM_TELA_PROPRIA);
        }
        if (req.getDeptId() != null) {
            Set<Long> depts = new HashSet<>(List.of(req.getDeptId()));
            deptApi.getChildDeptList(req.getDeptId()).forEach(d -> depts.add(d.getId()));
            q.in(AtivoDO::getDeptId, depts);
        }
        if (req.getBusca() != null && !req.getBusca().isBlank()) {
            String b = "%" + req.getBusca().trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            // MAC digitado de qualquer jeito (00:1B:4F, 00-1b-4f, 001b4f): compara só os dígitos hexadecimais
            String hex = pedacoDeMac(req.getBusca());
            q.and(w -> {
                w.apply("nome ILIKE {0}", b).or().apply("patrimonio ILIKE {0}", b).or().apply("numero_serie ILIKE {0}", b)
                        .or().apply("ip ILIKE {0}", b).or().apply("ips ILIKE {0}", b).or().apply("usuario_login ILIKE {0}", b)
                        .or().apply("modelo ILIKE {0}", b).or().apply("tag ILIKE {0}", b).or().apply("ramal ILIKE {0}", b)
                        .or().apply("mac ILIKE {0}", b);
                if (hex != null) {
                    w.or().apply("regexp_replace(lower(mac), '[^0-9a-f]', '', 'g') LIKE {0}", "%" + hex + "%");
                }
            });
        }
        if (req.getAlerta() != null) {
            switch (req.getAlerta()) {
                case "sem_suporte" -> q.eq(AtivoDO::getSoSemSuporte, true);
                case "antivirus" -> q.in(AtivoDO::getAntivirus, "desatualizado", "ausente").ne(AtivoDO::getOrigem, "manual");
                case "sem_contato" -> q.ne(AtivoDO::getOrigem, "manual").lt(AtivoDO::getUltimoContato, limiteContato());
                case "sem_ramal" -> q.ne(AtivoDO::getSituacao, "baixado").and(w -> w.isNull(AtivoDO::getRamal).or().eq(AtivoDO::getRamal, ""));
                case "sem_sinal" -> q.ne(AtivoDO::getSituacao, "baixado").apply(ULTIMO_SINAL + " < {0}", limiteContato());
                case "suprimento_baixo" -> q.ne(AtivoDO::getSituacao, "baixado").apply(MENOR_SUPRIMENTO + " < {0}", limiteSuprimento());
                default -> {
                }
            }
        }
        if (req.getSoftwareId() != null) {
            q.apply("EXISTS (SELECT 1 FROM cmdb.ativo_software x WHERE x.ativo_id = ativo.id AND x.deleted = 0 AND x.software_id = {0})",
                    req.getSoftwareId());
        }
        return q;
    }

    /** Sistemas, fabricantes e modelos que existem (no escopo de quem consulta), para os filtros. */
    public AtivoVOs.Opcoes opcoes() {
        AtivoVOs.Opcoes o = new AtivoVOs.Opcoes();
        o.setSistemas(cmdbAtivoMapper.valoresDistintos("so_nome"));
        o.setFabricantes(cmdbAtivoMapper.valoresDistintos("fabricante"));
        o.setModelos(cmdbAtivoMapper.valoresDistintos("modelo"));
        o.setTags(cmdbAtivoMapper.valoresDistintos("tag"));
        return o;
    }

    /**
     * Último sinal de vida do equipamento sem agente: a descoberta de rede viu o MAC ou o SNMP respondeu. Quem nunca foi
     * visto conta a partir do cadastro, para o recém-cadastrado não aparecer como sumido.
     */
    /** Menor nível (%) entre os suprimentos da impressora (toner, cilindro...) que informam o nível */
    static final String MENOR_SUPRIMENTO = "(SELECT min((c.dados::jsonb ->> 'percentual')::int) FROM cmdb.ativo_componente c"
            + " WHERE c.ativo_id = ativo.id AND c.tipo = 'suprimento' AND c.deleted = 0"
            + " AND (c.dados::jsonb ->> 'percentual') ~ '^[0-9]{1,3}$')";

    /** Abaixo de quantos % o suprimento está acabando: o mesmo limite do alerta "Toner ou suprimento acabando" */
    public int limiteSuprimento() {
        List<Integer> l = jdbcTemplate.queryForList("SELECT limite FROM cmdb.alerta_regra WHERE codigo = 'suprimento_baixo' AND deleted = 0",
                Integer.class);
        return l.isEmpty() || l.get(0) == null ? 10 : l.get(0);
    }

    static final String ULTIMO_SINAL = "coalesce(greatest((SELECT max(r.ultima_vez) FROM cmdb.rede_dispositivo r"
            + " WHERE r.ativo_id = ativo.id AND r.deleted = 0), ultimo_contato), create_time)";

    /**
     * SQL do nome da unidade de um departamento: a dele ou, num subsetor, a "mãe" (sobe a árvore de departamentos até
     * achar uma unidade de Unidades e endereços). Nulo fora de qualquer unidade. {@code coluna} é uma expressão fixa
     * do código (ex.: a.dept_id), nunca texto do usuário.
     */
    static String unidadeSql(String coluna) {
        return "(WITH RECURSIVE acima AS (SELECT id, parent_id, 0 AS n FROM system_dept WHERE id = " + coluna
                + " UNION ALL SELECT d.id, d.parent_id, acima.n + 1 FROM system_dept d JOIN acima ON d.id = acima.parent_id WHERE acima.n < 50)"
                + " SELECT u.name FROM acima JOIN monitor_unit u ON u.dept_id = acima.id AND u.deleted = 0"
                + " ORDER BY acima.n, u.status, u.name LIMIT 1)";
    }

    /** Texto que parece IPv4 vira inet; o resto, nulo (o CASE garante que o cast só roda no que passou na expressão) */
    static String inet(String expr) {
        return "(CASE WHEN " + expr + " ~ '^[0-9]{1,3}(\\.[0-9]{1,3}){3}$' THEN " + expr + "::inet END)";
    }

    /**
     * Gateway mais comum entre as placas de rede das máquinas com agente (OCS) que estão na mesma sub-rede do IP: serve
     * para o telefone que não informa o próprio gateway. Calculado na hora, nada copiado.
     */
    static String gatewayDaSubrede(String ip) {
        String gw = inet("(c.dados::jsonb ->> 'IPGATEWAY')"), sub = inet("(c.dados::jsonb ->> 'IPSUBNET')"),
                mascara = inet("(c.dados::jsonb ->> 'IPMASK')");
        return "(SELECT mode() WITHIN GROUP (ORDER BY " + gw + ") FROM cmdb.ativo_componente c WHERE c.tipo = 'rede' AND c.deleted = 0"
                + " AND c.dados LIKE '%IPGATEWAY%' AND " + gw + " IS NOT NULL AND " + gw + " <> '0.0.0.0'::inet"
                + " AND (" + inet(ip) + " & " + mascara + ") = " + sub + ")";
    }

    /** Colunas que a tela pode ordenar (só expressões daqui vão para o SQL, nunca o texto do usuário). */
    static final Map<String, String> ORDENS = Map.ofEntries(
            Map.entry("nome", "lower(nome)"), Map.entry("tag", "lower(tag)"), Map.entry("sistema", "lower(so_nome)"),
            Map.entry("usuario", "lower(coalesce((SELECT u.nickname FROM system_users u WHERE u.id = ativo.usuario_id), usuario_login))"),
            Map.entry("unidade", "lower(" + unidadeSql("ativo.dept_id") + ")"),
            Map.entry("ip", "(CASE WHEN ip ~ '^[0-9]{1,3}(\\.[0-9]{1,3}){3}$' THEN ip::inet END)"),
            Map.entry("contato", "ultimo_contato"), Map.entry("situacao", "situacao"), Map.entry("antivirus", "antivirus"),
            Map.entry("memoria", "memoria_mb"), Map.entry("tipo", "tipo"), Map.entry("patrimonio", "lower(patrimonio)"),
            Map.entry("disco", "disco_total_mb"), Map.entry("ramal", "nullif(ramal, '')"), Map.entry("paginas", "paginas"),
            Map.entry("suprimento", MENOR_SUPRIMENTO), Map.entry("mac", "upper(mac)"),
            Map.entry("fabricante", "lower(fabricante)"), Map.entry("modelo", "lower(modelo)"), Map.entry("serie", "lower(numero_serie)"),
            Map.entry("visto", "(SELECT max(r.ultima_vez) FROM cmdb.rede_dispositivo r WHERE r.ativo_id = ativo.id AND r.deleted = 0)"));

    static String ordenacao(String ordem, String direcao) {
        String expr = ORDENS.getOrDefault(ordem == null ? "nome" : ordem, ORDENS.get("nome"));
        String dir = "desc".equalsIgnoreCase(direcao) ? "DESC" : "ASC";
        return "ORDER BY " + expr + " " + dir + " NULLS LAST, id";
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /**
     * "00:1B:4F", "00-1b-4f" ou "001b4f" → "001b4f", para achar o MAC em qualquer formato. null quando o texto não
     * parece pedaço de MAC: menos de 4 dígitos, ou só algarismos sem separador (é mais provável ser ramal ou patrimônio).
     */
    static String pedacoDeMac(String busca) {
        String t = busca == null ? "" : busca.trim().toLowerCase(Locale.ROOT);
        String h = t.replaceAll("[^0-9a-f]", "");
        boolean separado = t.matches("[0-9a-f]{1,2}([:-][0-9a-f]{1,2}){1,5}")          // 00:1b:4f, 00-1B-4F
                || t.matches("[0-9a-f]{4}\\.[0-9a-f]{1,4}(\\.[0-9a-f]{1,4})?");          // 001b.4f12 (Cisco)
        boolean corrido = t.matches("[0-9a-f]{4,12}") && h.chars().anyMatch(Character::isLetter);
        return h.length() >= 4 && (separado || corrido) ? h : null;
    }

    /** MAC no formato da casa (00:1B:4F:12:34:56); vazio = null */
    static String mac(String bruto) {
        if (bruto == null || bruto.isBlank()) {
            return null;
        }
        String m = SnmpLeitura.mac(bruto);
        if (m == null || !bruto.strip().matches("[0-9A-Fa-f]{2}([:.\\-]?[0-9A-Fa-f]{2}){5}|[0-9A-Fa-f]{4}\\.[0-9A-Fa-f]{4}\\.[0-9A-Fa-f]{4}")) {
            throw exception(ATIVO_MAC_INVALIDO);
        }
        return m;
    }

    /** Outro ativo (fora o {@code ignorar}) com o MAC, em qualquer unidade: o mesmo telefone não entra duas vezes */
    void macLivre(String mac, Long ignorar) {
        if (mac == null) {
            return;
        }
        List<Map<String, Object>> l = jdbcTemplate.queryForList("SELECT nome FROM cmdb.ativo WHERE deleted = 0 AND upper(mac) = ?"
                + " AND id <> ? ORDER BY id LIMIT 1", mac.toUpperCase(Locale.ROOT), ignorar == null ? -1L : ignorar);
        if (!l.isEmpty()) {
            throw exception(ATIVO_MAC_EM_USO, mac, l.get(0).get("nome"));
        }
    }

    public Map<String, Long> contagens() {
        return contagens(false);
    }

    /**
     * Tipos que têm tela própria no inventário (Telefones, Impressoras): a tela Ativos não os lista, para nada aparecer
     * em dois lugares.
     */
    static final List<String> TIPOS_COM_TELA_PROPRIA = List.of("telefone", "impressora");

    /** Campos que a equipe digita num telefone vindo do SNMP para o CTI aprender o OID do modelo */
    static final Set<String> TELEFONE_ENSINA = Set.of("numero_serie", "modelo", "firmware");

    /** @param semTelefones os totais da tela Ativos, que não lista telefones nem impressoras (têm tela própria) */
    public Map<String, Long> contagens(boolean semTelefones) {
        java.util.function.Supplier<LambdaQueryWrapperX<AtivoDO>> base = () -> {
            LambdaQueryWrapperX<AtivoDO> w = new LambdaQueryWrapperX<>();
            if (semTelefones) {
                w.notIn(AtivoDO::getTipo, TIPOS_COM_TELA_PROPRIA);
            }
            return w;
        };
        Map<String, Long> c = new LinkedHashMap<>();
        c.put("todos", cmdbAtivoMapper.selectCount(base.get()));
        c.put("sem_suporte", cmdbAtivoMapper.selectCount(base.get().eq(AtivoDO::getSoSemSuporte, true)));
        c.put("antivirus", cmdbAtivoMapper.selectCount(base.get().in(AtivoDO::getAntivirus, "desatualizado", "ausente")
                .ne(AtivoDO::getOrigem, "manual")));
        c.put("sem_contato", cmdbAtivoMapper.selectCount(base.get().ne(AtivoDO::getOrigem, "manual")
                .lt(AtivoDO::getUltimoContato, limiteContato())));
        return c;
    }

    /**
     * Classifica o tipo de disco dos ativos que têm discos registrados e ainda não têm o tipo (os que existiam antes da
     * classificação). Os novos inventários já chegam classificados.
     */
    @DataPermission(enable = false)
    public int classificarDiscosPendentes() {
        List<ComponenteDO> discos = cmdbComponenteMapper.selectList(new LambdaQueryWrapperX<ComponenteDO>()
                .eq(ComponenteDO::getTipo, "disco")
                .apply("EXISTS (SELECT 1 FROM cmdb.ativo a WHERE a.id = ativo_componente.ativo_id AND a.deleted = 0 AND a.disco_tipo IS NULL)"));
        Map<Long, List<Map<String, String>>> porAtivo = new HashMap<>();
        for (ComponenteDO c : discos) {
            Map<String, String> d = new HashMap<>();
            lerDados(c.getDados()).forEach((k, v) -> d.put(k, v == null ? null : String.valueOf(v)));
            porAtivo.computeIfAbsent(c.getAtivoId(), k -> new ArrayList<>()).add(d);
        }
        int n = 0;
        for (Map.Entry<Long, List<Map<String, String>>> e : porAtivo.entrySet()) {
            String tipo = Normalizacao.discoTipo(e.getValue());
            if (tipo != null) {
                cmdbAtivoMapper.updateById(AtivoDO.builder().id(e.getKey()).discoTipo(tipo).build());
                n++;
            }
        }
        return n;
    }

    public AtivoVOs.Detalhe detalhe(Long id) {
        AtivoDO a = existente(id);
        AtivoVOs.Detalhe d = new AtivoVOs.Detalhe();
        d.setAtivo(converter(List.of(a)).get(0));
        if (d.getAtivo().getGateway() == null && a.getIp() != null && "telefone".equals(a.getTipo())) {
            // o telefone não informou o gateway: o das máquinas com agente na mesma sub-rede
            List<String> gw = jdbcTemplate.queryForList("SELECT " + gatewayDaSubrede("a.ip") + " FROM cmdb.ativo a WHERE a.id = ?",
                    String.class, id);
            if (!gw.isEmpty() && gw.get(0) != null) {
                d.getAtivo().setGateway(gw.get(0).replaceFirst("/32$", ""));
                d.getAtivo().setGatewayOrigem("sub-rede");
            }
        }
        for (ComponenteDO c : cmdbComponenteMapper.selectList(new LambdaQueryWrapperX<ComponenteDO>()
                .eq(ComponenteDO::getAtivoId, id).orderByAsc(ComponenteDO::getTipo).orderByAsc(ComponenteDO::getId))) {
            AtivoVOs.Componente vo = new AtivoVOs.Componente();
            vo.setId(c.getId());
            vo.setTipo(c.getTipo());
            vo.setDescricao(c.getDescricao());
            vo.setDados(lerDados(c.getDados()));
            d.getComponentes().add(vo);
        }
        List<AtivoSoftwareDO> instalados = cmdbAtivoSoftwareMapper.selectList(AtivoSoftwareDO::getAtivoId, id);
        Map<Long, SoftwareDO> catalogo = instalados.isEmpty() ? Map.of() : cmdbSoftwareMapper.selectByIds(
                instalados.stream().map(AtivoSoftwareDO::getSoftwareId).distinct().toList()).stream()
                .collect(Collectors.toMap(SoftwareDO::getId, s -> s));
        for (AtivoSoftwareDO x : instalados) {
            SoftwareDO s = catalogo.get(x.getSoftwareId());
            AtivoVOs.SoftwareInstalado vo = new AtivoVOs.SoftwareInstalado();
            vo.setId(x.getId());
            vo.setSoftwareId(x.getSoftwareId());
            vo.setNome(s == null ? "#" + x.getSoftwareId() : s.getNome());
            vo.setEditora(s == null ? null : s.getEditora());
            vo.setVersao(x.getVersao());
            vo.setInstaladoEm(x.getInstaladoEm());
            vo.setArquitetura(x.getArquitetura());
            d.getSoftwares().add(vo);
        }
        d.getSoftwares().sort(Comparator.comparing(s -> s.getNome().toLowerCase(Locale.ROOT)));
        d.setChamados(chamadosDoAtivo(id));
        d.setEstoque(pecasDoEstoque(id));
        return d;
    }

    /** Movimentos do estoque da GTI ligados a esta máquina (peça instalada ou retirada dela). */
    List<AtivoVOs.PecaEstoque> pecasDoEstoque(Long ativoId) {
        return jdbcTemplate.query("""
                SELECT m.quando, m.tipo, m.quantidade, i.descricao, t.nome AS tipo_item, i.identificador, m.pessoa, m.chamado_id
                FROM itsm.estoque_movimento m JOIN itsm.estoque_item i ON i.id = m.item_id
                LEFT JOIN itsm.estoque_tipo t ON t.id = i.tipo_id
                WHERE m.deleted = 0 AND m.ativo_id = ? ORDER BY m.quando DESC LIMIT 50
                """, (rs, n) -> {
            AtivoVOs.PecaEstoque p = new AtivoVOs.PecaEstoque();
            p.setQuando(rs.getTimestamp("quando").toLocalDateTime());
            p.setMovimento(rs.getString("tipo"));
            p.setQuantidade(rs.getInt("quantidade"));
            p.setItem(rs.getString("descricao"));
            p.setTipoItem(rs.getString("tipo_item"));
            p.setIdentificador(rs.getString("identificador"));
            p.setPessoa(rs.getString("pessoa"));
            long c = rs.getLong("chamado_id");
            p.setChamadoId(rs.wasNull() ? null : c);
            return p;
        }, ativoId);
    }

    public PageResult<AtivoVOs.Historico> historico(Long id, PageParam pagina) {
        existente(id);
        // o histórico dos ativos juntados neste pela limpeza aparece junto
        List<Long> ids = jdbcTemplate.queryForList("""
                WITH RECURSIVE m AS (SELECT id FROM cmdb.ativo WHERE id = ?
                    UNION SELECT a.id FROM cmdb.ativo a JOIN m ON a.mesclado_em = m.id)
                SELECT id FROM m LIMIT 1000
                """, Long.class, id);
        PageResult<HistoricoAtivoDO> p = cmdbHistoricoMapper.selectPage(pagina, new LambdaQueryWrapperX<HistoricoAtivoDO>()
                .in(HistoricoAtivoDO::getAtivoId, ids).orderByDesc(HistoricoAtivoDO::getQuando).orderByDesc(HistoricoAtivoDO::getId));
        Set<Long> usuarios = p.getList().stream().map(HistoricoAtivoDO::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nomes = usuarios.isEmpty() ? Map.of() : adminUserMapper.selectByIds(usuarios).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, AdminUserDO::getNickname));
        // o agente grava a unidade pelo número do departamento: mostra o nome
        Map<Long, String> depts = p.getList().stream().anyMatch(h -> "dept_id".equals(h.getCampo())) ? unidadeRedeService.nomesDept() : Map.of();
        List<AtivoVOs.Historico> l = new ArrayList<>();
        for (HistoricoAtivoDO h : p.getList()) {
            AtivoVOs.Historico vo = new AtivoVOs.Historico();
            vo.setId(h.getId());
            vo.setQuando(h.getQuando());
            vo.setTipo(h.getTipo());
            vo.setCampo(h.getCampo());
            boolean dept = "dept_id".equals(h.getCampo());
            vo.setAntes(dept ? UnidadeRedeService.textoDept(h.getAntes(), depts) : h.getAntes());
            vo.setDepois(dept ? UnidadeRedeService.textoDept(h.getDepois(), depts) : h.getDepois());
            vo.setUsuario(h.getUserId() == null ? "Agente" : nomes.getOrDefault(h.getUserId(), "#" + h.getUserId()));
            l.add(vo);
        }
        return new PageResult<>(l, p.getTotal());
    }

    public PageResult<AtivoVOs.SoftwareResp> softwares(String busca, PageParam pagina) {
        String b = busca == null || busca.isBlank() ? null
                : "%" + busca.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        int tamanho = Math.min(Math.max(pagina.getPageSize(), 1), 200);
        int deslocamento = (Math.max(pagina.getPageNo(), 1) - 1) * tamanho;
        List<AtivoVOs.SoftwareResp> l = new ArrayList<>();
        for (Map<String, Object> m : cmdbAtivoMapper.softwares(b, tamanho, deslocamento)) {
            AtivoVOs.SoftwareResp vo = new AtivoVOs.SoftwareResp();
            vo.setId(((Number) m.get("id")).longValue());
            vo.setNome((String) m.get("nome"));
            vo.setEditora((String) m.get("editora"));
            vo.setInstalacoes(((Number) m.get("instalacoes")).longValue());
            vo.setVersoes(((Number) m.get("versoes")).longValue());
            l.add(vo);
        }
        return new PageResult<>(l, cmdbAtivoMapper.contarSoftwares(b));
    }

    /** Ativos de uma pessoa (para escolher no chamado). */
    public List<AtivoVOs.Resp> doUsuario(Long usuarioId) {
        return converter(cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getUsuarioId, usuarioId)
                .ne(AtivoDO::getSituacao, "baixado").orderByDesc(AtivoDO::getUltimoContato)));
    }

    /** Ativos com estes IPs, o de contato mais recente primeiro (para dizer de quem é um IP visto nos logs). */
    public List<AtivoVOs.Resp> dosIps(Collection<String> ips) {
        if (ips.isEmpty()) {
            return List.of();
        }
        return converter(cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().in(AtivoDO::getIp, ips)
                .ne(AtivoDO::getSituacao, "baixado").orderByDesc(AtivoDO::getUltimoContato)));
    }

    // ======================================================================================= manutenção

    @Transactional(rollbackFor = Exception.class)
    public Long criar(AtivoVOs.CriarReq req, Long userId) {
        return criar(req, userId, "Cadastrado à mão");
    }

    /** @param comoFoi o que fica no histórico ("Cadastrado à mão", "Cadastrado sozinho pela descoberta de rede"...) */
    @Transactional(rollbackFor = Exception.class)
    public Long criar(AtivoVOs.CriarReq req, Long userId, String comoFoi) {
        if (!TIPOS.contains(req.getTipo())) {
            throw exception(ATIVO_TIPO_INVALIDO);
        }
        String mac = mac(req.getMac());
        macLivre(mac, null);
        AtivoDO a = AtivoDO.builder().nome(req.getNome().trim()).tipo(req.getTipo()).situacao("em_uso")
                .patrimonio(InventarioAgenteService.limpar(req.getPatrimonio(), 100)).numeroSerie(InventarioAgenteService.limpar(req.getNumeroSerie(), 100))
                .fabricante(InventarioAgenteService.limpar(req.getFabricante(), 255)).modelo(InventarioAgenteService.limpar(req.getModelo(), 255))
                .ip(InventarioAgenteService.limpar(req.getIp(), 64)).usuarioId(req.getUsuarioId()).deptId(req.getDeptId())
                .deptManual(req.getDeptId() != null).observacao(req.getObservacao()).origem("manual").antivirus("desconhecido")
                .soSemSuporte(false).mac(mac).ramal(InventarioAgenteService.limpar(req.getRamal(), 20)).build();
        if (a.getDeptId() == null && a.getUsuarioId() != null) {
            AdminUserDO u = adminUserMapper.selectById(a.getUsuarioId());
            a.setDeptId(u == null ? null : u.getDeptId());
        }
        cmdbAtivoMapper.insert(a);
        historico(a.getId(), userId, "manual", "cadastro", null, comoFoi);
        return a.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void atualizar(AtivoVOs.AtualizarReq req, Long userId) {
        AtivoDO a = existente(req.getId());
        boolean manual = "manual".equals(a.getOrigem());
        AtivoDO m = AtivoDO.builder().id(a.getId()).build();
        if (req.getSituacao() != null && !req.getSituacao().equals(a.getSituacao())) {
            if (!SITUACOES.contains(req.getSituacao())) {
                throw exception(ATIVO_SITUACAO_INVALIDA);
            }
            m.setSituacao(req.getSituacao());
            historico(a.getId(), userId, "manual", "situacao", a.getSituacao(), req.getSituacao());
        }
        if (req.getPatrimonio() != null && !Objects.equals(InventarioAgenteService.limpar(req.getPatrimonio(), 100), a.getPatrimonio())) {
            String novo = InventarioAgenteService.limpar(req.getPatrimonio(), 100);
            m.setPatrimonio(novo == null ? "" : novo);
            historico(a.getId(), userId, "manual", "patrimonio", a.getPatrimonio(), novo);
        }
        if (req.getObservacao() != null && !req.getObservacao().equals(a.getObservacao())) {
            m.setObservacao(req.getObservacao());
        }
        if (req.getRamal() != null) {
            String ramal = InventarioAgenteService.limpar(req.getRamal(), 20);
            if (!Objects.equals(ramal, vazio(a.getRamal()))) {
                m.setRamal(ramal == null ? "" : ramal);   // vazio apaga (o updateById não grava null)
                // digitado ou da planilha: vale até o aparelho informar outro pelo OID do modelo
                m.setRamalOrigem("manual");
                historico(a.getId(), userId, "manual", "ramal", vazio(a.getRamal()), ramal);
            }
        }
        if (req.getMac() != null && !req.getMac().isBlank()) {
            String novo = mac(req.getMac());
            if (!novo.equalsIgnoreCase(Objects.toString(a.getMac(), ""))) {
                if (!manual) {
                    throw exception(ATIVO_DO_AGENTE);
                }
                macLivre(novo, a.getId());
                m.setMac(novo);
                historico(a.getId(), userId, "manual", "mac", a.getMac(), novo);
            }
        }
        boolean semUnidade = false;
        if (Boolean.TRUE.equals(req.getDeptAutomatico())) {
            // volta para a regra das faixas: a do primeiro IP que cai numa; nenhum = sem unidade
            m.setDeptManual(false);
            Long dept = unidadeRedeService.unidadeDosIps(a.getIp(), a.getIps());
            if (!Objects.equals(dept, a.getDeptId())) {
                m.setDeptId(dept);
                semUnidade = dept == null;
                historico(a.getId(), userId, "manual", "dept_id", nomeDept(a.getDeptId()),
                        dept == null ? "nenhuma (nenhum IP numa faixa)" : nomeDept(dept) + " (pela faixa de IP)");
            }
        } else if (req.getDeptId() != null && !req.getDeptId().equals(a.getDeptId())) {
            m.setDeptId(req.getDeptId());
            m.setDeptManual(true);
            historico(a.getId(), userId, "manual", "dept_id", nomeDept(a.getDeptId()), nomeDept(req.getDeptId()));
        }
        if (req.getUsuarioId() != null && !req.getUsuarioId().equals(a.getUsuarioId())) {
            if (!manual) {
                throw exception(ATIVO_DO_AGENTE);   // o agente diz quem está logado
            }
            m.setUsuarioId(req.getUsuarioId());
            historico(a.getId(), userId, "manual", "usuario_id", nomeUsuario(a.getUsuarioId()), nomeUsuario(req.getUsuarioId()));
        }
        String[][] doAgente = {
                {"nome", req.getNome(), a.getNome()}, {"tipo", req.getTipo(), a.getTipo()},
                {"numero_serie", req.getNumeroSerie(), a.getNumeroSerie()}, {"fabricante", req.getFabricante(), a.getFabricante()},
                {"modelo", req.getModelo(), a.getModelo()}, {"ip", req.getIp(), a.getIp()},
                {"firmware", req.getFirmware(), a.getFirmware()}};
        // telefone: série, modelo e firmware digitados ensinam o OID do modelo ao CTI, mesmo no que veio do SNMP
        boolean telefone = "telefone".equals(a.getTipo());
        for (String[] c : doAgente) {
            if (c[1] == null || c[1].trim().equals(Objects.toString(c[2], ""))) {
                continue;
            }
            if ("firmware".equals(c[0]) && !telefone) {
                continue;
            }
            if (!manual && !(telefone && TELEFONE_ENSINA.contains(c[0]))) {
                throw exception(ATIVO_DO_AGENTE);
            }
            String v = c[1].trim();
            switch (c[0]) {
                case "nome" -> {
                    if (v.isEmpty()) {
                        continue;
                    }
                    m.setNome(v);
                }
                case "tipo" -> {
                    if (!TIPOS.contains(v)) {
                        throw exception(ATIVO_TIPO_INVALIDO);
                    }
                    m.setTipo(v);
                }
                case "numero_serie" -> m.setNumeroSerie(v);
                case "fabricante" -> m.setFabricante(v);
                case "modelo" -> m.setModelo(v);
                case "firmware" -> m.setFirmware(v);
                default -> m.setIp(v);
            }
            historico(a.getId(), userId, "manual", c[0], c[2], v);
        }
        cmdbAtivoMapper.updateById(m);
        if (semUnidade) {
            cmdbAtivoMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AtivoDO>()
                    .eq(AtivoDO::getId, a.getId()).set(AtivoDO::getDeptId, null));
        }
    }

    // ======================================================================================= chamados

    /** Liga um ativo a um chamado que o usuário pode ver. */
    @Transactional(rollbackFor = Exception.class)
    public void vincular(AtivoVOs.VinculoReq req, Long userId) {
        chamadoService.obter(req.getChamadoId(), userId);   // confere o escopo do chamado
        AtivoDO a = existente(req.getAtivoId());
        if (cmdbChamadoAtivoMapper.selectCount(new LambdaQueryWrapperX<ChamadoAtivoDO>().eq(ChamadoAtivoDO::getChamadoId, req.getChamadoId())
                .eq(ChamadoAtivoDO::getAtivoId, a.getId())) > 0) {
            return;
        }
        cmdbChamadoAtivoMapper.insert(ChamadoAtivoDO.builder().chamadoId(req.getChamadoId()).ativoId(a.getId()).userId(userId)
                .criadoEm(LocalDateTime.now()).build());
        chamadoService.registrarSistema(req.getChamadoId(), userId, "ativo", null, a.getNome());
        historico(a.getId(), userId, "manual", "chamado", null, "Ligado ao chamado #" + req.getChamadoId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void desvincular(AtivoVOs.VinculoReq req, Long userId) {
        chamadoService.obter(req.getChamadoId(), userId);
        AtivoDO a = existente(req.getAtivoId());
        List<ChamadoAtivoDO> l = cmdbChamadoAtivoMapper.selectList(new LambdaQueryWrapperX<ChamadoAtivoDO>()
                .eq(ChamadoAtivoDO::getChamadoId, req.getChamadoId()).eq(ChamadoAtivoDO::getAtivoId, a.getId()));
        if (l.isEmpty()) {
            return;
        }
        cmdbChamadoAtivoMapper.deleteByIds(l.stream().map(ChamadoAtivoDO::getId).toList());
        chamadoService.registrarSistema(req.getChamadoId(), userId, "ativo", a.getNome(), null);
        historico(a.getId(), userId, "manual", "chamado", "Ligado ao chamado #" + req.getChamadoId(), null);
    }

    /** Ativos ligados a um chamado (bloco do detalhe do chamado). */
    public List<AtivoVOs.Resp> doChamado(Long chamadoId, Long userId) {
        chamadoService.obter(chamadoId, userId);
        List<Long> ids = cmdbChamadoAtivoMapper.selectList(ChamadoAtivoDO::getChamadoId, chamadoId).stream()
                .map(ChamadoAtivoDO::getAtivoId).toList();
        return ids.isEmpty() ? List.of() : converter(cmdbAtivoMapper.selectByIds(ids));
    }

    private List<AtivoVOs.ChamadoVinculado> chamadosDoAtivo(Long ativoId) {
        List<ChamadoAtivoDO> l = cmdbChamadoAtivoMapper.selectList(new LambdaQueryWrapperX<ChamadoAtivoDO>()
                .eq(ChamadoAtivoDO::getAtivoId, ativoId).orderByDesc(ChamadoAtivoDO::getCriadoEm));
        if (l.isEmpty()) {
            return new ArrayList<>();
        }
        // o escopo do chamado vale aqui também: só aparecem os que o perfil enxerga
        Map<Long, ChamadoDO> chamados = chamadoMapper.selectByIds(l.stream().map(ChamadoAtivoDO::getChamadoId).toList()).stream()
                .collect(Collectors.toMap(ChamadoDO::getId, c -> c));
        List<AtivoVOs.ChamadoVinculado> res = new ArrayList<>();
        for (ChamadoAtivoDO x : l) {
            ChamadoDO c = chamados.get(x.getChamadoId());
            if (c == null) {
                continue;
            }
            AtivoVOs.ChamadoVinculado vo = new AtivoVOs.ChamadoVinculado();
            vo.setId(x.getId());
            vo.setChamadoId(c.getId());
            vo.setTitulo(c.getTitulo());
            vo.setStatus(c.getStatus());
            vo.setAbertoEm(c.getAbertoEm());
            res.add(vo);
        }
        return res;
    }

    // ======================================================================================= agentes

    public AtivoVOs.PainelAgentes painel() {
        AtivoVOs.PainelAgentes p = new AtivoVOs.PainelAgentes();
        p.setEndereco("/ocsinventory");
        p.setRedes(inventarioProperties.getAgenteRedes());
        p.setComSenha(inventarioProperties.getAgenteUsuario() != null && !inventarioProperties.getAgenteUsuario().isEmpty());
        p.setPrologoHoras(inventarioProperties.getPrologoHoras());
        p.setInventarioDias(inventarioProperties.getInventarioDias());
        p.setSemContatoDias(inventarioProperties.getSemContatoDias());
        Map<String, Long> porOrigem = new LinkedHashMap<>();
        for (String o : new String[]{"ocs", "glpi_agent", "manual"}) {
            porOrigem.put(o, cmdbAtivoMapper.selectCount(AtivoDO::getOrigem, o));
        }
        p.setPorOrigem(porOrigem);
        p.setVersoes(cmdbAtivoMapper.versoesAgente());
        p.setSemContato(cmdbAtivoMapper.selectCount(new LambdaQueryWrapperX<AtivoDO>().ne(AtivoDO::getOrigem, "manual")
                .lt(AtivoDO::getUltimoContato, limiteContato())));
        p.setUltimas24h(cmdbAtivoMapper.selectCount(new LambdaQueryWrapperX<AtivoDO>()
                .ge(AtivoDO::getUltimoInventario, LocalDateTime.now().minusHours(24))));
        p.setRecentes(converter(cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().ne(AtivoDO::getOrigem, "manual")
                .orderByDesc(AtivoDO::getUltimoInventario).last("LIMIT 15"))));
        return p;
    }

    // ======================================================================================= apoio

    AtivoDO existente(Long id) {
        AtivoDO a = id == null ? null : cmdbAtivoMapper.selectById(id);
        if (a == null) {
            throw exception(ATIVO_NAO_EXISTE);
        }
        return a;
    }

    LocalDateTime limiteContato() {
        return LocalDateTime.now().minusDays(inventarioProperties.getSemContatoDias());
    }

    private void historico(Long ativoId, Long userId, String tipo, String campo, String antes, String depois) {
        cmdbHistoricoMapper.insert(HistoricoAtivoDO.builder().ativoId(ativoId).quando(LocalDateTime.now()).tipo(tipo).campo(campo)
                .antes(antes).depois(depois).userId(userId).build());
    }

    /** Para o histórico: o nome da unidade (num subsetor, a "mãe"); fora de unidade, o do setor. */
    private String nomeDept(Long id) {
        if (id == null) {
            return null;
        }
        String unidade = unidadeRedeService.unidadeDe(List.of(id)).get(id);
        if (unidade != null) {
            return unidade;
        }
        DeptRespDTO d = deptApi.getDept(id);
        return d == null ? "#" + id : d.getName();
    }

    private String nomeUsuario(Long id) {
        if (id == null) {
            return null;
        }
        AdminUserDO u = adminUserMapper.selectById(id);
        return u == null ? "#" + id : u.getNickname();
    }

    private static Map<String, Object> lerDados(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return JsonUtils.parseObject(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    /** Todas as unidades (Unidades e endereços): departamento → nome, a ativa primeiro quando o departamento tem mais de uma */
    public Map<Long, String> unidadesPorDept() {
        Map<Long, String> res = new LinkedHashMap<>();
        jdbcTemplate.query("SELECT u.dept_id, u.name FROM monitor_unit u JOIN system_dept d ON d.id = u.dept_id AND d.deleted = 0"
                + " WHERE u.deleted = 0 ORDER BY u.status, u.name", rs -> {
                    res.putIfAbsent(rs.getLong("dept_id"), rs.getString("name"));
                });
        return res;
    }

    /**
     * Computadores (desktop e notebook) em uso por unidade, com os subsetores somados na unidade "mãe": departamento da
     * unidade → quantidade. Respeita o escopo de unidade de quem consulta.
     */
    public Map<Long, Long> computadoresPorUnidade() {
        Map<Long, Long> porDept = new HashMap<>();
        cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().in(AtivoDO::getTipo, "desktop", "notebook")
                        .eq(AtivoDO::getSituacao, "em_uso").isNotNull(AtivoDO::getDeptId))
                .forEach(a -> porDept.merge(a.getDeptId(), 1L, Long::sum));
        Map<Long, Long> unidade = unidadeRedeService.deptDaUnidade(porDept.keySet());
        Map<Long, Long> res = new HashMap<>();
        porDept.forEach((d, n) -> Optional.ofNullable(unidade.get(d)).ifPresent(u -> res.merge(u, n, Long::sum)));
        return res;
    }

    /** Nome da unidade de cada departamento: a dele ou, num subsetor, a unidade "mãe" (o primeiro acima que é unidade) */
    public Map<Long, String> nomesUnidade(Collection<Long> depts) {
        return unidadeRedeService.unidadeDe(depts);
    }

    List<AtivoVOs.Resp> converter(List<AtivoDO> lista) {
        if (lista.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> depts = lista.stream().map(AtivoDO::getDeptId).filter(Objects::nonNull).collect(Collectors.toSet());
        // a coluna diz "Unidade": só o nome em Unidades e endereços; setor que não é unidade fica sem nome ("—")
        Map<Long, String> nomesDept = nomesUnidade(depts);
        Set<Long> usuarios = lista.stream().map(AtivoDO::getUsuarioId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nomesUsuario = usuarios.isEmpty() ? Map.of() : adminUserMapper.selectByIds(usuarios).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, AdminUserDO::getNickname));
        LocalDateTime limite = limiteContato();
        List<AtivoVOs.Resp> res = new ArrayList<>();
        for (AtivoDO a : lista) {
            AtivoVOs.Resp r = new AtivoVOs.Resp();
            r.setId(a.getId());
            r.setTipo(a.getTipo());
            r.setNome(a.getNome());
            r.setSituacao(a.getSituacao());
            r.setPatrimonio(a.getPatrimonio());
            r.setTag(a.getTag());
            r.setNumeroSerie(a.getNumeroSerie());
            r.setFabricante(a.getFabricante());
            r.setModelo(a.getModelo());
            r.setSoNome(a.getSoNome());
            r.setSoVersao(a.getSoVersao());
            r.setSoArquitetura(a.getSoArquitetura());
            r.setSoSemSuporte(a.getSoSemSuporte());
            r.setCpu(a.getCpu());
            r.setCpuNucleos(a.getCpuNucleos());
            r.setMemoriaMb(a.getMemoriaMb());
            r.setDiscoTotalMb(a.getDiscoTotalMb());
            r.setDiscoLivreMb(a.getDiscoLivreMb());
            r.setDiscoTipo(a.getDiscoTipo());
            r.setIp(a.getIp());
            r.setIps(a.getIps());
            r.setMac(a.getMac());
            r.setDominio(a.getDominio());
            r.setUsuarioLogin(a.getUsuarioLogin());
            r.setUsuarioId(a.getUsuarioId());
            r.setUsuarioNome(a.getUsuarioId() == null ? null : nomesUsuario.get(a.getUsuarioId()));
            r.setDeptId(a.getDeptId());
            r.setDeptNome(a.getDeptId() == null ? null : nomesDept.get(a.getDeptId()));
            r.setDeptManual(a.getDeptManual());
            r.setAntivirus(a.getAntivirus());
            r.setOrigem(a.getOrigem());
            r.setAgente(a.getAgente());
            r.setPrimeiroInventario(a.getPrimeiroInventario());
            r.setUltimoInventario(a.getUltimoInventario());
            r.setUltimoContato(a.getUltimoContato());
            r.setSemContato(!"manual".equals(a.getOrigem()) && (a.getUltimoContato() == null || a.getUltimoContato().isBefore(limite)));
            r.setObservacao(a.getObservacao());
            r.setPaginas(a.getPaginas());
            r.setLocalizacao(a.getLocalizacao());
            r.setFirmware(a.getFirmware());
            r.setDescricaoSnmp(a.getDescricaoSnmp());
            r.setRamal(vazio(a.getRamal()));
            r.setRamalOrigem(a.getRamalOrigem());
            r.setGateway(a.getGateway());
            r.setGatewayOrigem(a.getGateway() == null ? null : "aparelho");
            res.add(r);
        }
        return res;
    }

}
