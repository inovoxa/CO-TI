package cn.iocoder.yudao.module.logs.service;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.logs.dominio.Fluxos;
import cn.iocoder.yudao.module.logs.dominio.Periodo;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.logs.enums.ErrorCodeConstants.CONSULTA_INVALIDA;

/**
 * Navegação na internet a partir do log de Web Filter do FortiGate (fluxo Firewall, subtype=webfilter): sites,
 * categorias, bloqueios e quem acessou. Não lê nada das máquinas: a pessoa e a máquina vêm do campo {@code user} do
 * FortiGate (com FSSO) ou, sem ele, do inventário, pela máquina que tem hoje aquele IP.
 *
 * <p>Consultar a navegação de uma pessoa, de um IP ou exportar fica registrado na auditoria.
 */
@Service
public class NavegacaoService {

    static final int MAX_EXPORTAR = 50_000;
    private static final int TOP = 10;
    private static final String WEBFILTER = "campos @> '{\"subtype\":\"webfilter\"}'";

    @Resource
    private DataSource dataSource;
    @Resource
    private AuditoriaService auditoriaService;
    @Resource
    private CabecalhoRelatorioService cabecalhoService;
    @Resource
    private AdminUserApi adminUserApi;

    private JdbcTemplate jdbc;

    @PostConstruct
    void iniciar() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.setQueryTimeout(60);
    }

    // ================================================================================== tipos

    /** Filtro da tela (também chega pela URL no exportar). */
    @Data
    public static class Filtro {
        /** hoje, ontem, 1h, 1d, 7d, 30d, tudo... (o mesmo da busca de logs); ignorado com {@code de} */
        private String periodo = "1d";
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime de;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime ate;
        /** Trecho do site ou do endereço */
        private String site;
        /** Categoria exata do FortiGate (catdesc) */
        private String categoria;
        /** IP de origem exato */
        private String ip;
        /** Pessoa: os IPs das máquinas dela no inventário, ou o login no campo user do FortiGate */
        private Long usuarioId;
        /** Unidade (departamento da unidade): pela faixa de IP de Unidades e endereços */
        private Long deptId;
        /** Só os bloqueados */
        private Boolean bloqueados;
        /** Categorias que não entram (ex.: as de trabalho, para o tempo estimado não contar o Teams e o e-mail) */
        private List<String> semCategorias;
        /** Minutos sem acesso que encerram uma sessão de navegação, na estimativa de tempo (1 a 30) */
        private Integer intervalo = 5;
        private Integer pagina = 1;
        private Integer tamanho = 50;
    }

    /** {@code minutos}: tempo estimado de navegação naquele site, categoria ou máquina. */
    public record Item(String valor, long total, long bloqueados, long minutos) {
    }

    /** Quem estava num IP: pelo FortiGate (user) ou pela máquina do inventário que tem hoje esse IP. */
    public record Quem(String ip, String maquina, Long ativoId, String usuario, Long usuarioId, String unidade) {
    }

    public record ItemIp(Quem quem, long total, long bloqueados, long minutos) {
    }

    /** {@code minutos}: tempo estimado de navegação no filtro (soma das sessões de cada máquina). */
    public record Resumo(long acessos, long bloqueados, long sites, long ips, long minutos, int intervalo,
                         List<Item> sitesMais, List<Item> categorias, List<ItemIp> quem, String periodo) {
    }

    public record Acesso(LocalDateTime momento, String site, String url, String categoria, boolean bloqueado,
                         String loginFortigate, Quem quem) {
    }

    public record Acessos(List<Acesso> lista, long total, boolean maisQue) {
    }

    public record Unidade(Long deptId, String nome) {
    }

    // ================================================================================== consultas

    public Resumo resumo(Filtro f, Long quemConsulta) {
        auditar("logs.navegacao_consulta", f, quemConsulta);
        return calcular(f);
    }

    private Resumo calcular(Filtro f) {
        Onde w = onde(f);
        Map<String, Object> t = jdbc.queryForMap("SELECT count(*) AS acessos, "
                + "count(*) FILTER (WHERE campos->>'action' = 'blocked') AS bloqueados, "
                + "count(DISTINCT campos->>'hostname') AS sites, count(DISTINCT campos->>'srcip') AS ips "
                + "FROM logs.mensagem WHERE " + w.sql, w.p.toArray());
        int intervalo = intervalo(f);
        List<Item> sites = top("campos->>'hostname'", w, intervalo);
        List<Item> categorias = top("campos->>'catdesc'", w, intervalo);
        List<Item> ips = top("campos->>'srcip'", w, intervalo);
        Map<String, Quem> quem = quem(ips.stream().map(Item::valor).toList());
        long total = tempo("'total'", w, null, intervalo).getOrDefault("total", 0L);
        return new Resumo(n(t.get("acessos")), n(t.get("bloqueados")), n(t.get("sites")), n(t.get("ips")), total,
                intervalo, sites, categorias,
                ips.stream().map(i -> new ItemIp(quem.get(i.valor()), i.total(), i.bloqueados(), i.minutos())).toList(),
                w.periodo.rotulo());
    }

    public Acessos acessos(Filtro f) {
        Onde w = onde(f);
        int tamanho = Math.max(1, Math.min(f.getTamanho() == null ? 50 : f.getTamanho(), 200));
        int pagina = Math.max(1, f.getPagina() == null ? 1 : f.getPagina());
        List<Object> p = new ArrayList<>(w.p);
        p.add(tamanho);
        p.add((long) (pagina - 1) * tamanho);
        List<Acesso> lista = linhas(w, " LIMIT ? OFFSET ?", p);
        List<Object> pc = new ArrayList<>(w.p);
        pc.add(ConsultaLogsService.LIMITE_TOTAL + 1);
        Long total = jdbc.queryForObject("SELECT count(*) FROM (SELECT 1 FROM logs.mensagem WHERE " + w.sql
                + " LIMIT ?) x", Long.class, pc.toArray());
        long t = total == null ? 0 : total;
        return new Acessos(lista, Math.min(t, ConsultaLogsService.LIMITE_TOTAL), t > ConsultaLogsService.LIMITE_TOTAL);
    }

    /** Quantos bloqueios recentes entram no relatório em PDF */
    static final int BLOQUEIOS_NO_RELATORIO = 30;

    /**
     * Relatório de Navegação em PDF do filtro da tela: números, categorias, sites, máquinas e os últimos bloqueios, com o
     * cabeçalho do órgão. Sempre fica na auditoria.
     */
    public HistoricoNavegadorService.Relatorio relatorio(Filtro f, Long quem) {
        Resumo r = calcular(f);
        Filtro soBloqueios = BeanUtils.toBean(f, Filtro.class);
        soBloqueios.setBloqueados(true);
        Onde wb = onde(soBloqueios);
        List<Object> p = new ArrayList<>(wb.p);
        p.add(BLOQUEIOS_NO_RELATORIO);
        List<Acesso> bloqueios = linhas(wb, " LIMIT ?", p);

        List<String> filtro = new ArrayList<>();
        if (f.getUsuarioId() != null) {
            AdminUserRespDTO u = adminUserApi.getUser(f.getUsuarioId());
            filtro.add("Pessoa: " + (u == null ? "#" + f.getUsuarioId() : u.getNickname() + " (" + u.getUsername() + ")"));
        }
        if (texto(f.getIp()) != null) {
            filtro.add("IP: " + texto(f.getIp()));
        }
        if (f.getDeptId() != null) {
            unidades().stream().filter(x -> f.getDeptId().equals(x.deptId())).findFirst()
                    .ifPresent(x -> filtro.add("Unidade: " + x.nome()));
        }
        if (texto(f.getSite()) != null) {
            filtro.add("Site: " + texto(f.getSite()));
        }
        if (texto(f.getCategoria()) != null) {
            filtro.add("Categoria: " + texto(f.getCategoria()));
        }
        if (Boolean.TRUE.equals(f.getBloqueados())) {
            filtro.add("Só bloqueados");
        }
        if (f.getSemCategorias() != null && !f.getSemCategorias().isEmpty()) {
            filtro.add("Sem as categorias: " + String.join(", ", f.getSemCategorias()));
        }
        AdminUserRespDTO analista = quem == null ? null : adminUserApi.getUser(quem);
        LocalDateTime agora = LocalDateTime.now(HistoricoNavegadorService.FUSO).withNano(0);
        byte[] pdf = Pdf.gerar(RelatorioNavegacaoHtml.montar(new RelatorioNavegacaoHtml.Dados(cabecalhoService.obter(),
                analista == null ? null : analista.getNickname(), agora, filtro, r, bloqueios)));
        auditar("logs.navegacao_relatorio", f, quem);
        return new HistoricoNavegadorService.Relatorio(pdf, "Relatorio_Navegacao_"
                + agora.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".pdf");
    }

    /** Planilha com os acessos do filtro (no máximo {@link #MAX_EXPORTAR} linhas, os mais recentes). */
    public List<Planilha.Aba> exportar(Filtro f, Long quemConsulta) {
        Onde w = onde(f);
        auditar("logs.navegacao_exportar", f, quemConsulta);
        List<Object> p = new ArrayList<>(w.p);
        p.add(MAX_EXPORTAR);
        List<List<Object>> linhas = new ArrayList<>();
        for (Acesso a : linhas(w, " LIMIT ?", p)) {
            Quem q = a.quem();
            linhas.add(Arrays.asList(Planilha.dataHora(a.momento()), q == null ? null : q.ip(), q == null ? null : q.maquina(),
                    a.loginFortigate() != null ? a.loginFortigate() : q == null ? null : q.usuario(),
                    q == null ? null : q.unidade(), a.site(), a.url(), a.categoria(), a.bloqueado() ? "Bloqueado" : "Liberado"));
        }
        return List.of(new Planilha.Aba("Navegação", List.of("Data e hora", "IP", "Máquina", "Pessoa", "Unidade", "Site",
                "Endereço", "Categoria", "Resultado"), linhas));
    }

    /** Unidades de Unidades e endereços que têm faixa de IP (sem faixa, o filtro não teria como achar nada). */
    public List<Unidade> unidades() {
        return jdbc.query("""
                SELECT u.dept_id, u.name FROM monitor_unit u JOIN system_dept d ON d.id = u.dept_id AND d.deleted = 0
                WHERE u.deleted = 0 AND u.status = 0 AND EXISTS (SELECT 1 FROM cmdb.unidade_rede r WHERE r.dept_id = u.dept_id)
                ORDER BY u.name
                """, (rs, i) -> new Unidade(rs.getLong(1), rs.getString(2)));
    }

    // ================================================================================== montagem

    private record Onde(String sql, List<Object> p, Periodo periodo) {
    }

    private Onde onde(Filtro f) {
        Periodo periodo;
        try {
            periodo = Periodo.de(f.getPeriodo(), f.getDe(), f.getAte(), LocalDateTime.now());
        } catch (IllegalArgumentException e) {
            throw exception(CONSULTA_INVALIDA, e.getMessage());
        }
        StringBuilder sql = new StringBuilder("fluxo = ? AND " + WEBFILTER);
        List<Object> p = new ArrayList<>(List.of(Fluxos.FIREWALL));
        if (periodo.de() != null) {
            sql.append(" AND momento >= ?");
            p.add(Timestamp.valueOf(periodo.de()));
        }
        sql.append(" AND momento < ?");
        p.add(Timestamp.valueOf(periodo.ate()));
        if (texto(f.getSite()) != null) {
            String like = "%" + texto(f.getSite()).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            sql.append(" AND (campos->>'hostname' ILIKE ? OR campos->>'url' ILIKE ?)");
            p.add(like);
            p.add(like);
        }
        if (texto(f.getCategoria()) != null) {
            sql.append(" AND campos->>'catdesc' = ?");
            p.add(texto(f.getCategoria()));
        }
        if (texto(f.getIp()) != null) {
            sql.append(" AND campos->>'srcip' = ?");
            p.add(texto(f.getIp()));
        }
        if (Boolean.TRUE.equals(f.getBloqueados())) {
            sql.append(" AND campos @> '{\"action\":\"blocked\"}'");
        }
        if (f.getSemCategorias() != null && !f.getSemCategorias().isEmpty()) {
            sql.append(" AND NOT (coalesce(campos->>'catdesc', '') = ANY(?))");
            p.add(f.getSemCategorias().stream().filter(Objects::nonNull).toArray(String[]::new));
        }
        if (f.getUsuarioId() != null) {
            List<String> ips = jdbc.queryForList("""
                    SELECT DISTINCT btrim(x) FROM cmdb.ativo a, unnest(string_to_array(coalesce(a.ips, a.ip), ',')) x
                    WHERE a.usuario_id = ? AND a.deleted = 0 AND a.mesclado_em IS NULL AND btrim(x) <> ''
                    """, String.class, f.getUsuarioId());
            String login = jdbc.query("SELECT username FROM system_users WHERE id = ?", rs -> rs.next() ? rs.getString(1) : null,
                    f.getUsuarioId());
            sql.append(" AND (campos->>'srcip' = ANY(?) OR lower(regexp_replace(coalesce(campos->>'user', ''), '^.*\\\\', '')) = ?)");
            p.add(ips.toArray(new String[0]));
            p.add(login == null ? "\u0000" : login.toLowerCase(Locale.ROOT));
        }
        if (f.getDeptId() != null) {
            // faixas da unidade (sem barra: .0 vale /24, senão o IP sozinho), comparadas direto como inet
            List<String> faixas = jdbc.queryForList("""
                    SELECT btrim(split_part(cidr, '/', 1)) || '/' ||
                           CASE WHEN position('/' IN cidr) > 0 THEN btrim(split_part(cidr, '/', 2))
                                WHEN btrim(cidr) LIKE '%.0' THEN '24' ELSE '32' END
                    FROM cmdb.unidade_rede WHERE dept_id = ?
                    """, String.class, f.getDeptId()).stream()
                    .filter(c -> c.matches("\\d{1,3}(\\.\\d{1,3}){3}/\\d{1,2}")).toList();
            sql.append(" AND CASE WHEN campos->>'srcip' ~ '^\\d{1,3}(\\.\\d{1,3}){3}$' "
                    + "THEN (campos->>'srcip')::inet <<= ANY(?::inet[]) ELSE false END");
            p.add(faixas.toArray(new String[0]));
        }
        return new Onde(sql.toString(), p, periodo);
    }

    private List<Item> top(String expr, Onde w, int intervalo) {
        List<Object> p = new ArrayList<>(w.p);
        p.add(TOP);
        List<Item> itens = jdbc.query("SELECT " + expr + " AS v, count(*) AS t, count(*) FILTER (WHERE campos->>'action' = 'blocked') AS b "
                        + "FROM logs.mensagem WHERE " + w.sql + " AND " + expr + " IS NOT NULL GROUP BY 1 ORDER BY 2 DESC LIMIT ?",
                (rs, i) -> new Item(rs.getString("v"), rs.getLong("t"), rs.getLong("b"), 0), p.toArray());
        if (itens.isEmpty()) {
            return itens;
        }
        Map<String, Long> minutos = tempo(expr, w, itens.stream().map(Item::valor).toList(), intervalo);
        return itens.stream().map(i -> new Item(i.valor(), i.total(), i.bloqueados(), minutos.getOrDefault(i.valor(), 0L))).toList();
    }

    /**
     * Tempo estimado de navegação, em minutos, de cada valor de {@code expr} (só os de {@code valores}; null = todos).
     * Os acessos de cada máquina (IP) são postos em ordem; os que vêm até {@code intervalo} minutos depois do anterior
     * são a mesma sessão, que dura do primeiro ao último acesso mais 1 minuto. O FortiGate não diz quanto tempo a
     * página ficou aberta: é estimativa.
     */
    Map<String, Long> tempo(String expr, Onde w, List<String> valores, int intervalo) {
        List<Object> p = new ArrayList<>(w.p);
        String soValores = "";
        if (valores != null) {
            soValores = " AND " + expr + " = ANY(?)";
            p.add(valores.toArray(new String[0]));
        }
        p.add(intervalo);
        Map<String, Long> r = new HashMap<>();
        jdbc.query("WITH a AS (SELECT " + expr + " AS g, campos->>'srcip' AS ip, momento FROM logs.mensagem WHERE " + w.sql + soValores + "), "
                + "b AS (SELECT g, ip, momento, CASE WHEN momento - lag(momento) OVER (PARTITION BY g, ip ORDER BY momento) "
                + "<= make_interval(mins => ?) THEN 0 ELSE 1 END AS nova FROM a), "
                + "c AS (SELECT g, ip, momento, sum(nova) OVER (PARTITION BY g, ip ORDER BY momento) AS s FROM b), "
                + "d AS (SELECT g, max(momento) - min(momento) AS dur FROM c GROUP BY g, ip, s) "
                + "SELECT g, round(sum(extract(epoch FROM dur) / 60 + 1))::bigint AS minutos FROM d WHERE g IS NOT NULL GROUP BY g",
                rs -> {
                    r.put(rs.getString("g"), rs.getLong("minutos"));
                }, p.toArray());
        return r;
    }

    private static int intervalo(Filtro f) {
        return f.getIntervalo() == null ? 5 : Math.max(1, Math.min(f.getIntervalo(), 30));
    }

    private List<Acesso> linhas(Onde w, String limite, List<Object> p) {
        record Bruto(LocalDateTime momento, String site, String url, String categoria, boolean bloqueado, String ip, String login) {
        }
        List<Bruto> brutos = jdbc.query("SELECT momento, campos->>'hostname' AS site, campos->>'url' AS url, "
                + "campos->>'catdesc' AS categoria, campos->>'action' = 'blocked' AS bloqueado, campos->>'srcip' AS ip, "
                + "nullif(campos->>'user', '') AS login FROM logs.mensagem WHERE " + w.sql + " ORDER BY momento DESC" + limite,
                (rs, i) -> new Bruto(rs.getTimestamp("momento").toLocalDateTime(), rs.getString("site"), rs.getString("url"),
                        rs.getString("categoria"), rs.getBoolean("bloqueado"), rs.getString("ip"), rs.getString("login")),
                p.toArray());
        Map<String, Quem> quem = quem(brutos.stream().map(Bruto::ip).filter(Objects::nonNull).distinct().toList());
        return brutos.stream().map(b -> new Acesso(b.momento(), b.site(), b.url(), b.categoria(), b.bloqueado(), b.login(),
                b.ip() == null ? null : quem.getOrDefault(b.ip(), new Quem(b.ip(), null, null, null, null, null)))).toList();
    }

    /** Máquina do inventário que tem hoje cada IP (a de contato mais recente), a pessoa dela e a unidade da faixa. */
    Map<String, Quem> quem(List<String> ips) {
        if (ips.isEmpty()) {
            return Map.of();
        }
        Map<String, Quem> r = new HashMap<>();
        jdbc.query("""
                SELECT DISTINCT ON (x.ip) x.ip, a.id AS ativo_id, a.nome AS maquina, u.id AS usuario_id, u.nickname AS usuario,
                       d.name AS unidade
                FROM unnest(?::text[]) AS x(ip)
                LEFT JOIN cmdb.ativo a ON a.deleted = 0 AND a.mesclado_em IS NULL AND a.situacao <> 'baixado'
                     AND (a.ip = x.ip OR x.ip = ANY(string_to_array(replace(coalesce(a.ips, ''), ' ', ''), ',')))
                LEFT JOIN system_users u ON u.id = a.usuario_id AND u.deleted = 0
                LEFT JOIN system_dept d ON d.id = cmdb.unidade_dos_ips(x.ip) AND d.deleted = 0
                ORDER BY x.ip, a.ultimo_contato DESC NULLS LAST, a.id DESC
                """, rs -> {
            String ip = rs.getString("ip");
            r.put(ip, new Quem(ip, rs.getString("maquina"), (Long) rs.getObject("ativo_id"), rs.getString("usuario"),
                    (Long) rs.getObject("usuario_id"), rs.getString("unidade")));
        }, (Object) ips.toArray(new String[0]));
        return r;
    }

    /** Navegação de uma pessoa ou de um IP, e toda exportação, ficam na auditoria (dado pessoal). */
    private void auditar(String acao, Filtro f, Long quemConsulta) {
        boolean pessoal = f.getUsuarioId() != null || texto(f.getIp()) != null;
        if (!pessoal && !acao.endsWith("exportar") && !acao.endsWith("relatorio")) {
            return;
        }
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("periodo", f.getDe() != null ? f.getDe() + " a " + (f.getAte() == null ? "agora" : f.getAte()) : f.getPeriodo());
        if (f.getUsuarioId() != null) {
            d.put("usuarioId", f.getUsuarioId());
        }
        if (texto(f.getIp()) != null) {
            d.put("ip", texto(f.getIp()));
        }
        if (texto(f.getSite()) != null) {
            d.put("site", texto(f.getSite()));
        }
        if (texto(f.getCategoria()) != null) {
            d.put("categoria", texto(f.getCategoria()));
        }
        if (f.getSemCategorias() != null && !f.getSemCategorias().isEmpty()) {
            d.put("semCategorias", f.getSemCategorias());
        }
        if (f.getDeptId() != null) {
            d.put("deptId", f.getDeptId());
        }
        auditoriaService.registrar(acao, quemConsulta, null, d);
    }

    private static String texto(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static long n(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

}
