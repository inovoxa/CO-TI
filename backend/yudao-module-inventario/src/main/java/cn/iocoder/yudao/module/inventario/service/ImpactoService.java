package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImpactoVOs;
import cn.iocoder.yudao.module.inventario.dominio.Topologia;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.sql.Array;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Mapa de impacto: grava as ligações calculadas das portas dos switches ({@link Topologia}) e responde "o que fica sem
 * rede se este equipamento parar" e "de quem ele depende".
 */
@Service
@Slf4j
public class ImpactoService {

    /** Ligação que não é vista de novo (máquina desligada) fica estes dias antes de sair */
    static final int DIAS_SEM_VER = 7;
    /** Teto da lista de afetados (um switch central pode ter milhares atrás) */
    static final int MAXIMO_AFETADOS = 5000;

    static final Map<String, String> TIPOS = Map.of("desktop", "Computador", "notebook", "Notebook", "servidor", "Servidor",
            "virtual", "Máquina virtual", "impressora", "Impressora", "monitor", "Monitor", "rede", "Rede", "telefone", "Telefone",
            "outro", "Outro");
    static final Map<Integer, String> ESTADOS = Map.of(0, "Fora do ar", 1, "No ar", 2, "Pendente", 3, "Manutenção");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private AuditoriaService auditoriaService;
    /** Monitores SNMP do Kuma: "monitorado por" na ficha do switch */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private List<AlvosSnmpExternos> fontesExternas = List.of();

    // ================================================================================================ cálculo

    /**
     * Recalcula as ligações a partir de tudo o que está em cmdb.switch_porta. Chamado no fim de cada varredura SNMP e
     * depois da consulta avulsa de um switch. Devolve quantas ligações foram vistas agora.
     */
    @Transactional(rollbackFor = Exception.class)
    public synchronized int recalcular() {
        List<Topologia.Porta> portas = portas();
        Map<String, Long> porMac = porMac();
        Map<String, Long> porNome = porNome();

        List<Topologia.Ligacao> ligacoes = Topologia.calcular(portas, porMac, porNome);
        Timestamp agora = Timestamp.valueOf(LocalDateTime.now());
        if (!ligacoes.isEmpty()) {
            List<Object[]> linhas = new ArrayList<>();
            for (Topologia.Ligacao l : ligacoes) {
                linhas.add(new Object[]{l.origemId(), l.destinoId(), l.tipo(), cortar(l.porta(), 255),
                        l.vistoEm() == null ? agora : Timestamp.valueOf(l.vistoEm())});
            }
            jdbcTemplate.batchUpdate("INSERT INTO cmdb.ligacao (origem_id, destino_id, tipo, porta, visto_em) VALUES (?, ?, ?, ?, ?)"
                    + " ON CONFLICT (origem_id, destino_id) DO UPDATE SET tipo = EXCLUDED.tipo, porta = EXCLUDED.porta,"
                    + " visto_em = greatest(cmdb.ligacao.visto_em, EXCLUDED.visto_em)", linhas);
            Long[] origens = ligacoes.stream().map(Topologia.Ligacao::origemId).toArray(Long[]::new);
            Long[] destinos = ligacoes.stream().map(Topologia.Ligacao::destinoId).toArray(Long[]::new);
            // o equipamento apareceu em outro lugar: a ligação antiga sai já; e nada fica ao contrário de uma nova
            jdbcTemplate.update(con -> {
                var ps = con.prepareStatement("DELETE FROM cmdb.ligacao l WHERE l.fonte = 'auto' AND ("
                        + " (l.destino_id = ANY (?) AND (l.origem_id, l.destino_id) NOT IN (SELECT * FROM unnest(?::bigint[], ?::bigint[])))"
                        + " OR (l.destino_id, l.origem_id) IN (SELECT * FROM unnest(?::bigint[], ?::bigint[])))");
                Array d = con.createArrayOf("bigint", destinos);
                Array o = con.createArrayOf("bigint", origens);
                ps.setArray(1, d);
                ps.setArray(2, o);
                ps.setArray(3, d);
                ps.setArray(4, o);
                ps.setArray(5, d);
                return ps;
            });
        }
        int velhas = jdbcTemplate.update("DELETE FROM cmdb.ligacao WHERE fonte = 'auto' AND visto_em < now() - make_interval(days => ?)",
                DIAS_SEM_VER);
        log.info("[impacto] {} ligações vistas agora; {} antigas removidas", ligacoes.size(), velhas);
        return ligacoes.size();
    }

    /** Tudo o que está em cmdb.switch_porta (de switches não excluídos) */
    List<Topologia.Porta> portas() {
        return jdbcTemplate.query(
                "SELECT p.switch_id, p.porta, p.tipo, p.mac, p.vizinho, p.vizinho_porta, p.macs_na_porta, p.visto_em"
                        + " FROM cmdb.switch_porta p JOIN cmdb.ativo s ON s.id = p.switch_id AND s.deleted = 0",
                (rs, i) -> new Topologia.Porta(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), (Integer) rs.getObject(7), data(rs.getTimestamp(8))));
    }

    /** MAC → ativo: o principal e os das placas de rede (a chave da placa começa pelo MAC); repetido fica o mais antigo */
    Map<String, Long> porMac() {
        Map<String, Long> porMac = new HashMap<>();
        jdbcTemplate.query("SELECT upper(a.mac), a.id FROM cmdb.ativo a WHERE a.deleted = 0 AND a.situacao <> 'baixado' AND a.mac IS NOT NULL"
                        + " UNION ALL SELECT upper(left(c.chave, 17)), a.id FROM cmdb.ativo_componente c JOIN cmdb.ativo a ON a.id = c.ativo_id"
                        + " AND a.deleted = 0 AND a.situacao <> 'baixado' WHERE c.deleted = 0 AND c.tipo = 'rede' ORDER BY 2",
                rs -> {
                    porMac.putIfAbsent(rs.getString(1), rs.getLong(2));
                });
        return porMac;
    }

    /** Nome (sem domínio) e IP → ativo, para o vizinho LLDP; equipamento de rede tem preferência */
    Map<String, Long> porNome() {
        Map<String, Long> porNome = new HashMap<>();
        jdbcTemplate.query("SELECT id, nome, ip FROM cmdb.ativo WHERE deleted = 0 AND situacao <> 'baixado'"
                        + " ORDER BY (tipo = 'rede') DESC, id",
                rs -> {
                    String n = Topologia.normalizarNome(rs.getString(2));
                    if (n != null) {
                        porNome.putIfAbsent(n, rs.getLong(1));
                    }
                    String ip = Topologia.normalizarNome(rs.getString(3));
                    if (ip != null) {
                        porNome.putIfAbsent(ip, rs.getLong(1));
                    }
                });
        return porNome;
    }

    /** Há portas de switch lidas mas nenhuma ligação calculada (a primeira subida depois desta versão) */
    public boolean semLigacoesComPortas() {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT NOT EXISTS (SELECT 1 FROM cmdb.ligacao) AND EXISTS (SELECT 1 FROM cmdb.switch_porta)", Boolean.class));
    }

    // ================================================================================================ consulta

    /**
     * O que fica sem rede se o ativo parar, e de quem ele depende. O alcance de dados vem de quem abriu a ficha: aqui só
     * entra o ID que a tela já pôde ver, como na aba Portas.
     */
    public ImpactoVOs.Impacto impacto(Long ativoId) {
        ImpactoVOs.Impacto r = new ImpactoVOs.Impacto();
        r.setSemDados(Boolean.FALSE.equals(jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM cmdb.ligacao)", Boolean.class)));

        // ---- de quem depende (um pai por nível; se houver dois, o visto mais recente)
        Set<Integer> niveis = new HashSet<>();
        jdbcTemplate.query("""
                WITH RECURSIVE acima AS (
                    SELECT l.origem_id AS id, l.porta, l.visto_em, 1 AS n, ARRAY[l.destino_id, l.origem_id] AS c
                    FROM cmdb.ligacao l WHERE l.destino_id = ?
                    UNION ALL
                    SELECT l.origem_id, l.porta, l.visto_em, a.n + 1, a.c || l.origem_id
                    FROM cmdb.ligacao l JOIN acima a ON l.destino_id = a.id
                    WHERE a.n < 30 AND NOT l.origem_id = ANY (a.c))
                SELECT a.id, a.porta, a.n, t.nome, t.tipo, t.ip
                FROM acima a JOIN cmdb.ativo t ON t.id = a.id AND t.deleted = 0
                ORDER BY a.n, a.visto_em DESC
                """, rs -> {
            int n = rs.getInt(3);
            if (niveis.add(n)) {
                ImpactoVOs.Acima x = new ImpactoVOs.Acima();
                x.setAtivoId(rs.getLong(1));
                x.setPorta(rs.getString(2));
                x.setNivel(n);
                x.setNome(rs.getString(4));
                x.setTipo(rs.getString(5));
                x.setIp(rs.getString(6));
                r.getAcima().add(x);
            }
        }, ativoId);

        // ---- o que está abaixo, em qualquer nível
        List<String> ips = new ArrayList<>();
        Map<String, String> ativoDoIp = new HashMap<>();
        Map<String, String> ativoDoNome = new HashMap<>();
        jdbcTemplate.query("SELECT nome, ip, ips FROM cmdb.ativo WHERE id = ?", rs -> {
            guardarEnderecos(rs.getString(1), rs.getString(2), rs.getString(3), ativoDoIp, ativoDoNome);
        }, ativoId);
        monitoradoPor(r, new HashSet<>(ativoDoIp.keySet()));
        LocalDateTime[] ultimo = {null};
        Map<Long, ImpactoVOs.Pessoa> pessoas = new LinkedHashMap<>();
        jdbcTemplate.query("""
                WITH RECURSIVE abaixo AS (
                    SELECT l.destino_id AS id, l.origem_id AS pai_id, l.porta, l.visto_em, 1 AS nivel, ARRAY[l.origem_id, l.destino_id] AS c
                    FROM cmdb.ligacao l WHERE l.origem_id = ?
                    UNION ALL
                    SELECT l.destino_id, l.origem_id, l.porta, l.visto_em, a.nivel + 1, a.c || l.destino_id
                    FROM cmdb.ligacao l JOIN abaixo a ON l.origem_id = a.id
                    WHERE a.nivel < 30 AND NOT l.destino_id = ANY (a.c))
                SELECT * FROM (
                    SELECT DISTINCT ON (x.id) x.id, x.pai_id, x.porta, x.nivel, x.visto_em, t.nome, t.tipo, t.ip, t.ips, t.situacao,
                        coalesce(u.nickname, t.usuario_login) AS usuario, t.usuario_id, p.nome AS pai_nome,
                        """ + AtivoService.unidadeSql("t.dept_id") + """
                         AS unidade
                    FROM abaixo x JOIN cmdb.ativo t ON t.id = x.id AND t.deleted = 0
                    LEFT JOIN system_users u ON u.id = t.usuario_id AND u.deleted = 0
                    LEFT JOIN cmdb.ativo p ON p.id = x.pai_id
                    WHERE x.id <> ?
                    ORDER BY x.id, x.nivel) s
                ORDER BY s.nivel, lower(s.nome)
                LIMIT ?
                """, rs -> {
            ImpactoVOs.Afetado f = new ImpactoVOs.Afetado();
            f.setAtivoId(rs.getLong("id"));
            f.setPaiId(rs.getLong("pai_id"));
            f.setPaiNome(rs.getString("pai_nome"));
            f.setPorta(rs.getString("porta"));
            f.setNivel(rs.getInt("nivel"));
            f.setVistoEm(data(rs.getTimestamp("visto_em")));
            f.setNome(rs.getString("nome"));
            f.setTipo(rs.getString("tipo"));
            f.setIp(rs.getString("ip"));
            f.setSituacao(rs.getString("situacao"));
            f.setUsuario(rs.getString("usuario"));
            f.setUnidade(rs.getString("unidade"));
            r.getAfetados().add(f);
            if (f.getVistoEm() != null && (ultimo[0] == null || f.getVistoEm().isAfter(ultimo[0]))) {
                ultimo[0] = f.getVistoEm();
            }
            Object uid = rs.getObject("usuario_id");
            f.setUsuarioId(uid == null ? null : ((Number) uid).longValue());
            if (uid != null) {
                ImpactoVOs.Pessoa p = pessoas.computeIfAbsent(((Number) uid).longValue(), id -> {
                    ImpactoVOs.Pessoa n = new ImpactoVOs.Pessoa();
                    n.setUsuarioId(id);
                    n.setNome(f.getUsuario());
                    n.setEquipamentos(0);
                    return n;
                });
                p.setEquipamentos(p.getEquipamentos() + 1);
            }
            guardarEnderecos(f.getNome(), f.getIp(), rs.getString("ips"), ativoDoIp, ativoDoNome);
        }, ativoId, ativoId, MAXIMO_AFETADOS + 1);
        if (r.getAfetados().size() > MAXIMO_AFETADOS) {
            r.getAfetados().remove(r.getAfetados().size() - 1);
            r.setCortado(true);
        }
        r.setAtualizadoEm(ultimo[0]);
        r.getPessoas().addAll(pessoas.values());

        // ---- resumos
        Map<String, Integer> porUnidade = new TreeMap<>();
        for (ImpactoVOs.Afetado f : r.getAfetados()) {
            r.getPorTipo().merge(f.getTipo(), 1, Integer::sum);
            porUnidade.merge(f.getUnidade() == null ? "Sem unidade" : f.getUnidade(), 1, Integer::sum);
        }
        porUnidade.forEach((nome, n) -> {
            ImpactoVOs.Unidade u = new ImpactoVOs.Unidade();
            u.setNome(nome);
            u.setEquipamentos(n);
            r.getUnidades().add(u);
        });
        r.getUnidades().sort(Comparator.comparing(ImpactoVOs.Unidade::getEquipamentos).reversed());
        r.getPessoas().sort(Comparator.comparing(p -> p.getNome() == null ? "" : p.getNome().toLowerCase(Locale.ROOT)));

        // ---- sistemas: monitores cujo alvo é o próprio ativo ou um afetado (pelo IP ou pelo nome)
        jdbcTemplate.query("SELECT id, nome, alvo, estado FROM monitor.monitor WHERE deleted = 0 AND ativo AND alvo IS NOT NULL ORDER BY lower(nome)",
                rs -> {
                    String host = hostDoAlvo(rs.getString(3));
                    if (host == null) {
                        return;
                    }
                    String onde = ativoDoIp.get(host);
                    if (onde == null) {
                        onde = ativoDoNome.get(Topologia.normalizarNome(host));
                    }
                    if (onde != null) {
                        ImpactoVOs.Sistema s = new ImpactoVOs.Sistema();
                        s.setMonitorId(rs.getLong(1));
                        s.setNome(rs.getString(2));
                        s.setAlvo(rs.getString(3));
                        s.setEstado(rs.getObject(4) == null ? null : rs.getInt(4));
                        s.setAtivoNome(onde);
                        r.getSistemas().add(s);
                    }
                });
        return r;
    }

    /** Planilha do impacto: equipamentos, pessoas e sistemas. */
    public List<Planilha.Aba> exportar(Long ativoId, Long userId) {
        ImpactoVOs.Impacto r = impacto(ativoId);
        String nome = jdbcTemplate.queryForObject("SELECT nome FROM cmdb.ativo WHERE id = ?", String.class, ativoId);
        List<List<Object>> equipamentos = new ArrayList<>();
        for (ImpactoVOs.Afetado f : r.getAfetados()) {
            equipamentos.add(Arrays.asList(f.getNome(), TIPOS.getOrDefault(f.getTipo(), f.getTipo()), f.getIp(), f.getUsuario(),
                    f.getUnidade(), f.getPaiNome(), f.getPorta(), f.getNivel(), Planilha.dataHora(f.getVistoEm())));
        }
        List<List<Object>> pessoas = new ArrayList<>();
        for (ImpactoVOs.Pessoa p : r.getPessoas()) {
            pessoas.add(Arrays.asList(p.getNome(), p.getEquipamentos()));
        }
        List<List<Object>> sistemas = new ArrayList<>();
        for (ImpactoVOs.Sistema s : r.getSistemas()) {
            sistemas.add(Arrays.asList(s.getNome(), s.getAlvo(), s.getAtivoNome(), s.getEstado() == null ? null : ESTADOS.get(s.getEstado())));
        }
        auditoriaService.registrar("relatorio.exportado", userId, null,
                Map.of("relatorio", "inventario_impacto", "ativo", nome == null ? "" : nome, "linhas", equipamentos.size()));
        return List.of(
                new Planilha.Aba("Equipamentos", List.of("Equipamento", "Tipo", "IP", "Usuário", "Unidade", "Ligado em", "Porta",
                        "Nível", "Visto em"), equipamentos),
                new Planilha.Aba("Pessoas", List.of("Pessoa", "Equipamentos"), pessoas),
                new Planilha.Aba("Sistemas", List.of("Monitor", "Alvo", "Equipamento", "Estado"), sistemas));
    }

    // ================================================================================================ apoio

    /** Monitores de fora (Kuma) cujo IP é um dos do ativo. Fonte fora do ar não atrapalha a ficha. */
    private void monitoradoPor(ImpactoVOs.Impacto r, Set<String> ipsDoAtivo) {
        if (ipsDoAtivo.isEmpty()) {
            return;
        }
        for (AlvosSnmpExternos f : fontesExternas) {
            try {
                for (AlvosSnmpExternos.Alvo a : f.guardados()) {
                    if (a.ip() != null && ipsDoAtivo.contains(a.ip().toLowerCase(Locale.ROOT))) {
                        ImpactoVOs.Monitorado m = new ImpactoVOs.Monitorado();
                        m.setOrigem(a.origem());
                        m.setNome(a.nome());
                        m.setEstado(a.estado());
                        r.getMonitoradoPor().add(m);
                    }
                }
            } catch (RuntimeException e) {
                log.info("[impacto] {} sem resposta: {}", f.getClass().getSimpleName(), e.getMessage());
            }
        }
    }

    /**
     * Host do alvo de um monitor: a URL perde esquema, porta e caminho; "host:porta" perde a porta. Minúsculo.
     */
    static String hostDoAlvo(String alvo) {
        if (alvo == null || alvo.isBlank()) {
            return null;
        }
        String a = alvo.trim();
        String host;
        if (a.contains("://")) {
            try {
                host = URI.create(a.replace(" ", "%20")).getHost();
            } catch (IllegalArgumentException e) {
                return null;
            }
        } else {
            host = a.split("/", 2)[0];
            int doisPontos = host.lastIndexOf(':');
            // só tira a porta quando há um ":" (IPv6 tem vários e fica como está)
            if (doisPontos > 0 && host.indexOf(':') == doisPontos) {
                host = host.substring(0, doisPontos);
            }
        }
        if (host == null || host.isBlank()) {
            return null;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        return host;
    }

    private static void guardarEnderecos(String nome, String ip, String ips, Map<String, String> porIp, Map<String, String> porNome) {
        if (ip != null && !ip.isBlank()) {
            porIp.putIfAbsent(ip.trim().toLowerCase(Locale.ROOT), nome);
        }
        if (ips != null) {
            for (String i : ips.split(",")) {
                if (!i.isBlank()) {
                    porIp.putIfAbsent(i.trim().toLowerCase(Locale.ROOT), nome);
                }
            }
        }
        String n = Topologia.normalizarNome(nome);
        if (n != null) {
            porNome.putIfAbsent(n, nome);
        }
    }

    private static LocalDateTime data(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    private static String cortar(String s, int max) {
        return s == null ? null : s.length() > max ? s.substring(0, max) : s;
    }

}
