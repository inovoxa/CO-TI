package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.config.InventarioProperties;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.TopologiaVOs;
import cn.iocoder.yudao.module.inventario.dominio.FabricanteMac;
import cn.iocoder.yudao.module.inventario.dominio.Faixas;
import cn.iocoder.yudao.module.inventario.dominio.Topologia;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Array;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Topologia de uma unidade: os equipamentos dela que aparecem no mapa de impacto (cmdb.ligacao), mais os que estão no
 * caminho acima deles (o switch central, mesmo de outra unidade), com o estado dos monitores do CTI e do Kuma, e os
 * MACs desconhecidos nas portas de acesso dos switches da árvore.
 */
@Service
@Slf4j
public class TopologiaService {

    /** Teto de equipamentos numa árvore (uma unidade enorme vira um desenho ilegível de qualquer jeito) */
    static final int MAXIMO_NOS = 3000;
    /** Ordem de gravidade: fora pesa mais que pendente, que pesa mais que manutenção, que pesa mais que no ar */
    private static final List<Integer> GRAVIDADE = List.of(0, 2, 3, 1);
    static final Map<Integer, String> ESTADOS = Map.of(0, "Fora do ar", 1, "No ar", 2, "Pendente", 3, "Manutenção");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ImpactoService impactoService;
    @Resource
    private AuditoriaService auditoriaService;
    @Resource
    private InventarioProperties inventarioProperties;
    @Autowired(required = false)
    private List<AlvosSnmpExternos> fontesExternas = List.of();

    public TopologiaVOs.Topologia unidade(Long deptId) {
        TopologiaVOs.Topologia t = new TopologiaVOs.Topologia();
        t.setDeptId(deptId);
        t.setSemDados(Boolean.FALSE.equals(jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM cmdb.ligacao)", Boolean.class)));
        Long unidadeId = null;
        for (Map<String, Object> u : jdbcTemplate.queryForList(
                "SELECT id, name FROM monitor_unit WHERE dept_id = ? AND deleted = 0 ORDER BY status, name LIMIT 1", deptId)) {
            unidadeId = ((Number) u.get("id")).longValue();
            t.setUnidade((String) u.get("name"));
        }
        if (t.getUnidade() == null) {
            t.setUnidade(jdbcTemplate.query("SELECT name FROM system_dept WHERE id = ?", rs -> rs.next() ? rs.getString(1) : null, deptId));
        }
        t.setMonitores(monitores(unidadeId));
        t.setSituacao(situacao(deptId));

        // ---- equipamentos: os da unidade (e subsetores) que estão no mapa, e todos acima deles
        Set<Long> dentro = new HashSet<>();
        List<Long> ids = jdbcTemplate.query("""
                WITH RECURSIVE deps AS (
                    SELECT id FROM system_dept WHERE id = ?
                    UNION
                    SELECT d.id FROM system_dept d JOIN deps ON d.parent_id = deps.id WHERE d.deleted = 0),
                dentro AS (
                    SELECT a.id FROM cmdb.ativo a
                    WHERE a.deleted = 0 AND a.situacao <> 'baixado' AND a.dept_id IN (SELECT id FROM deps)
                      AND EXISTS (SELECT 1 FROM cmdb.ligacao l WHERE l.origem_id = a.id OR l.destino_id = a.id)),
                acima AS (
                    SELECT id, 0 AS n, ARRAY[id] AS c FROM dentro
                    UNION ALL
                    SELECT l.origem_id, acima.n + 1, acima.c || l.origem_id
                    FROM cmdb.ligacao l JOIN acima ON l.destino_id = acima.id
                    WHERE acima.n < 30 AND NOT l.origem_id = ANY (acima.c))
                SELECT x.id, bool_or(x.n = 0) AS dentro FROM acima x
                JOIN cmdb.ativo a ON a.id = x.id AND a.deleted = 0
                GROUP BY x.id
                LIMIT ?
                """, (rs, i) -> {
            if (rs.getBoolean(2)) {
                dentro.add(rs.getLong(1));
            }
            return rs.getLong(1);
        }, deptId, MAXIMO_NOS);
        if (ids.isEmpty()) {
            t.setLink(link(unidadeId));
            t.setDiagnostico(diagnostico());
            return t;
        }

        Map<Long, TopologiaVOs.No> nos = new LinkedHashMap<>();
        Map<String, Long> porIp = new HashMap<>();
        Map<String, Long> porNomeNo = new HashMap<>();
        jdbcTemplate.query(con -> {
            var ps = con.prepareStatement("SELECT a.id, a.nome, a.tipo, a.ip, a.ips, coalesce(u.nickname, a.usuario_login)"
                    + " FROM cmdb.ativo a LEFT JOIN system_users u ON u.id = a.usuario_id AND u.deleted = 0"
                    + " WHERE a.id = ANY (?) ORDER BY lower(a.nome)");
            ps.setArray(1, con.createArrayOf("bigint", ids.toArray()));
            return ps;
        }, rs -> {
            TopologiaVOs.No n = new TopologiaVOs.No();
            n.setId(rs.getLong(1));
            n.setNome(rs.getString(2));
            n.setTipo(rs.getString(3));
            n.setIp(rs.getString(4));
            n.setUsuario(rs.getString(6));
            n.setForaDaUnidade(!dentro.contains(n.getId()));
            nos.put(n.getId(), n);
            enderecos(n.getId(), rs.getString(2), rs.getString(4), rs.getString(5), porIp, porNomeNo);
        });

        // ---- quem está acima de cada um (dentro da árvore; se houver dois, o visto mais recente)
        LocalDateTime[] ultimo = {null};
        jdbcTemplate.query(con -> {
            var ps = con.prepareStatement("SELECT DISTINCT ON (destino_id) destino_id, origem_id, porta, visto_em FROM cmdb.ligacao"
                    + " WHERE destino_id = ANY (?) AND origem_id = ANY (?) ORDER BY destino_id, visto_em DESC");
            Array a = con.createArrayOf("bigint", ids.toArray());
            ps.setArray(1, a);
            ps.setArray(2, a);
            return ps;
        }, rs -> {
            TopologiaVOs.No n = nos.get(rs.getLong(1));
            if (n != null) {
                n.setPaiId(rs.getLong(2));
                n.setPorta(rs.getString(3));
                Timestamp v = rs.getTimestamp(4);
                n.setVistoEm(v == null ? null : v.toLocalDateTime());
                if (n.getVistoEm() != null && (ultimo[0] == null || n.getVistoEm().isAfter(ultimo[0]))) {
                    ultimo[0] = n.getVistoEm();
                }
            }
        });
        t.setAtualizadoEm(ultimo[0]);

        // ---- estado: monitores do CTI (pelo host do alvo) e do Kuma (pelo IP)
        jdbcTemplate.query("SELECT nome, alvo, estado FROM monitor.monitor WHERE deleted = 0 AND ativo AND alvo IS NOT NULL", rs -> {
            String host = ImpactoService.hostDoAlvo(rs.getString(2));
            if (host == null) {
                return;
            }
            Long id = porIp.get(host);
            if (id == null) {
                id = porNomeNo.get(Topologia.normalizarNome(host));
            }
            if (id != null) {
                aplicar(nos.get(id), rs.getObject(3) == null ? null : rs.getInt(3), "Monitor " + rs.getString(1));
            }
        });
        for (AlvosSnmpExternos f : fontesExternas) {
            try {
                for (AlvosSnmpExternos.Alvo a : f.guardados()) {
                    Long id = a.ip() == null ? null : porIp.get(a.ip().toLowerCase(Locale.ROOT));
                    if (id != null) {
                        aplicar(nos.get(id), a.estado(), a.origem() + (a.nome() == null ? "" : " · " + a.nome()));
                    }
                }
            } catch (RuntimeException e) {
                log.info("[topologia] {} sem resposta: {}", f.getClass().getSimpleName(), e.getMessage());
            }
        }
        t.getNos().addAll(nos.values());

        // ---- MACs desconhecidos nas portas de acesso dos switches da árvore
        Set<Long> switches = new HashSet<>(nos.keySet());
        List<Topologia.Desconhecido> desc = Topologia.desconhecidos(impactoService.portas(), impactoService.porMac(), switches);
        if (!desc.isEmpty()) {
            Map<String, String[]> descoberta = new HashMap<>();
            Set<String> ignorados = new HashSet<>();
            jdbcTemplate.query(con -> {
                var ps = con.prepareStatement("SELECT DISTINCT ON (upper(mac)) upper(mac), ip, nome, ignorado FROM cmdb.rede_dispositivo"
                        + " WHERE deleted = 0 AND upper(mac) = ANY (?) ORDER BY upper(mac), ultima_vez DESC");
                ps.setArray(1, con.createArrayOf("varchar", desc.stream().map(Topologia.Desconhecido::mac).toArray()));
                return ps;
            }, rs -> {
                if (rs.getBoolean(4)) {
                    ignorados.add(rs.getString(1));
                } else {
                    descoberta.put(rs.getString(1), new String[]{rs.getString(2), rs.getString(3)});
                }
            });
            for (Topologia.Desconhecido d : desc) {
                if (ignorados.contains(d.mac())) {
                    continue; // a equipe já marcou como ignorado em Inventário → Rede
                }
                TopologiaVOs.Desconhecido v = new TopologiaVOs.Desconhecido();
                v.setSwitchId(d.switchId());
                TopologiaVOs.No sw = nos.get(d.switchId());
                v.setSwitchNome(sw == null ? null : sw.getNome());
                v.setPorta(d.porta());
                v.setMac(d.mac());
                String[] r = descoberta.get(d.mac());
                if (r != null) {
                    v.setIp(r[0]);
                    v.setNome(r[1]);
                }
                FabricanteMac.Info f = FabricanteMac.de(d.mac());
                v.setFabricante(f == null ? null : f.fabricante());
                v.setAleatorio(Topologia.macAleatorio(d.mac()));
                v.setVistoEm(d.vistoEm());
                t.getDesconhecidos().add(v);
            }
        }
        t.setLink(link(unidadeId));
        if (Boolean.TRUE.equals(t.getSemDados()) || t.getNos().isEmpty()) {
            t.setDiagnostico(diagnostico());
        }
        return t;
    }

    /** Onde a corrente parou quando não há nenhuma ligação: credencial, Kuma, resposta do SNMP, portas lidas */
    /** Setores da unidade: ela e os subsetores */
    private static final String DEPS = """
            WITH RECURSIVE deps AS (
                SELECT id FROM system_dept WHERE id = ?
                UNION
                SELECT d.id FROM system_dept d JOIN deps ON d.parent_id = deps.id WHERE d.deleted = 0)
            """;

    /** Monitores ativos da unidade: o principal primeiro, depois os fora do ar, depois pelo nome */
    List<TopologiaVOs.Monitor> monitores(Long unidadeId) {
        if (unidadeId == null) {
            return new ArrayList<>();
        }
        return jdbcTemplate.query("SELECT nome, alvo, papel, estado FROM monitor.monitor WHERE deleted = 0 AND ativo AND unidade_id = ?"
                + " ORDER BY papel = 'principal' DESC, estado = 0 DESC, lower(nome) LIMIT 30", (rs, i) -> {
            TopologiaVOs.Monitor m = new TopologiaVOs.Monitor();
            m.setNome(rs.getString(1));
            m.setAlvo(rs.getString(2));
            m.setPapel(rs.getString(3));
            m.setEstado(rs.getObject(4) == null ? null : rs.getInt(4));
            return m;
        }, unidadeId);
    }

    /**
     * O que a unidade tem e até onde cada switch dela chegou. Switch da unidade = equipamento de rede do inventário
     * cadastrado nela, ou switch do Kuma cujo IP cai numa faixa da unidade.
     */
    TopologiaVOs.Situacao situacao(Long deptId) {
        TopologiaVOs.Situacao s = new TopologiaVOs.Situacao();
        int[] total = {0};
        jdbcTemplate.query(DEPS + "SELECT tipo, count(*) FROM cmdb.ativo WHERE deleted = 0 AND situacao <> 'baixado'"
                + " AND dept_id IN (SELECT id FROM deps) GROUP BY tipo ORDER BY count(*) DESC", rs -> {
            s.getPorTipo().put(rs.getString(1), rs.getInt(2));
            total[0] += rs.getInt(2);
        }, deptId);
        s.setAtivos(total[0]);
        List<Faixas.Faixa> faixas = new ArrayList<>();
        jdbcTemplate.query("SELECT id, cidr FROM cmdb.unidade_rede WHERE dept_id = ? ORDER BY cidr", rs -> {
            s.getFaixas().add(rs.getString(2));
            try {
                faixas.add(Faixas.Faixa.de(rs.getLong(1), rs.getString(2), deptId));
            } catch (IllegalArgumentException e) {
                log.debug("[topologia] faixa ignorada: {}", e.getMessage());
            }
        }, deptId);

        Map<String, TopologiaVOs.SwitchUnidade> porIp = new LinkedHashMap<>();
        jdbcTemplate.query(DEPS + "SELECT nome, ip FROM cmdb.ativo WHERE deleted = 0 AND situacao <> 'baixado' AND tipo = 'rede'"
                + " AND ip IS NOT NULL AND dept_id IN (SELECT id FROM deps) ORDER BY lower(nome)", rs -> {
            TopologiaVOs.SwitchUnidade w = new TopologiaVOs.SwitchUnidade();
            w.setIp(rs.getString(2));
            w.setNome(rs.getString(1));
            w.setOrigem("Inventário");
            porIp.putIfAbsent(w.getIp(), w);
        }, deptId);
        if (!faixas.isEmpty()) {
            for (AlvosSnmpExternos f : fontesExternas) {
                try {
                    for (AlvosSnmpExternos.Alvo a : f.guardados()) {
                        if (a.ip() == null || Faixas.doIp(a.ip(), faixas).isEmpty()) {
                            continue;
                        }
                        TopologiaVOs.SwitchUnidade w = porIp.computeIfAbsent(a.ip(), k -> {
                            TopologiaVOs.SwitchUnidade n = new TopologiaVOs.SwitchUnidade();
                            n.setIp(k);
                            n.setNome(a.nome());
                            return n;
                        });
                        w.setOrigem(a.origem());
                        w.setEstado(a.estado());
                    }
                } catch (RuntimeException e) {
                    log.info("[topologia] {} sem resposta: {}", f.getClass().getSimpleName(), e.getMessage());
                }
            }
        }
        if (porIp.isEmpty()) {
            return s;
        }
        String[] ips = porIp.keySet().toArray(String[]::new);
        jdbcTemplate.query(con -> {
            var ps = con.prepareStatement("SELECT DISTINCT ON (a.ip) a.ip, a.id, a.dept_id IN (" + DEPS + " SELECT id FROM deps),"
                    + " coalesce(u.name, d.name), (SELECT count(*) FROM cmdb.switch_porta p WHERE p.switch_id = a.id)"
                    + " FROM cmdb.ativo a LEFT JOIN system_dept d ON d.id = a.dept_id"
                    + " LEFT JOIN monitor_unit u ON u.dept_id = a.dept_id AND u.deleted = 0"
                    + " WHERE a.deleted = 0 AND a.ip = ANY (?) ORDER BY a.ip, a.situacao = 'baixado', a.id");
            ps.setLong(1, deptId);
            ps.setArray(2, con.createArrayOf("varchar", ips));
            return ps;
        }, rs -> {
            TopologiaVOs.SwitchUnidade w = porIp.get(rs.getString(1));
            w.setAtivoId(rs.getLong(2));
            w.setOutraUnidade(!rs.getBoolean(3));
            w.setUnidadeDoAtivo(rs.getBoolean(3) ? null : rs.getString(4));
            w.setPortas(rs.getInt(5));
        });
        jdbcTemplate.query(con -> {
            var ps = con.prepareStatement("SELECT ip, ultima_resposta IS NOT NULL, erro FROM cmdb.snmp_alvo WHERE deleted = 0 AND ip = ANY (?)");
            ps.setArray(1, con.createArrayOf("varchar", ips));
            return ps;
        }, rs -> {
            TopologiaVOs.SwitchUnidade w = porIp.get(rs.getString(1));
            w.setRespondeu(rs.getBoolean(2));
            w.setErro(rs.getString(3));
        });
        s.getSwitches().addAll(porIp.values());
        return s;
    }

    TopologiaVOs.Diagnostico diagnostico() {
        TopologiaVOs.Diagnostico d = new TopologiaVOs.Diagnostico();
        d.setCredenciais(jdbcTemplate.queryForObject("SELECT count(*) FROM cmdb.snmp_credencial WHERE deleted = 0 AND ativo", Integer.class));
        d.setServidoresKuma(jdbcTemplate.queryForObject("SELECT count(*) FROM monitor.kuma_servidor WHERE deleted = 0", Integer.class));
        int kuma = 0;
        for (AlvosSnmpExternos f : fontesExternas) {
            try {
                kuma += f.guardados().size();
            } catch (RuntimeException e) {
                log.debug("[topologia] fonte externa sem lista: {}", e.getMessage());
            }
        }
        d.setSwitchesDoKuma(kuma);
        jdbcTemplate.query("SELECT count(*), count(ultima_resposta), max(ultima_tentativa) FROM cmdb.snmp_alvo WHERE deleted = 0", rs -> {
            d.setTentados(rs.getInt(1));
            d.setResponderam(rs.getInt(2));
            Timestamp u = rs.getTimestamp(3);
            d.setUltimaVarredura(u == null ? null : u.toLocalDateTime());
        });
        d.setComPortas(jdbcTemplate.queryForObject("SELECT count(DISTINCT switch_id) FROM cmdb.switch_porta", Integer.class));
        d.setIntervaloHoras(inventarioProperties.getSnmpIntervaloMs() / 3_600_000.0);
        d.setErros(jdbcTemplate.queryForList("SELECT ip || ': ' || erro FROM cmdb.snmp_alvo WHERE deleted = 0 AND erro IS NOT NULL"
                + " ORDER BY ultima_tentativa DESC NULLS LAST LIMIT 5", String.class));
        return d;
    }

    /** Planilha da topologia: equipamentos (com quem está acima e o estado) e desconhecidos. */
    public List<Planilha.Aba> exportar(Long deptId, Long userId) {
        TopologiaVOs.Topologia t = unidade(deptId);
        Map<Long, String> nomes = new HashMap<>();
        t.getNos().forEach(n -> nomes.put(n.getId(), n.getNome()));
        List<List<Object>> equipamentos = new ArrayList<>();
        for (TopologiaVOs.No n : t.getNos()) {
            equipamentos.add(Arrays.asList(n.getNome(), ImpactoService.TIPOS.getOrDefault(n.getTipo(), n.getTipo()), n.getIp(),
                    n.getUsuario(), n.getPaiId() == null ? null : nomes.get(n.getPaiId()), n.getPorta(),
                    n.getEstado() == null ? "Sem monitor" : ESTADOS.getOrDefault(n.getEstado().getEstado(), "Sem verificação"),
                    n.getEstado() == null ? null : n.getEstado().getOrigem(), Planilha.simNao(n.getForaDaUnidade()),
                    Planilha.dataHora(n.getVistoEm())));
        }
        List<List<Object>> desconhecidos = new ArrayList<>();
        for (TopologiaVOs.Desconhecido d : t.getDesconhecidos()) {
            desconhecidos.add(Arrays.asList(d.getSwitchNome(), d.getPorta(), d.getMac(), d.getIp(), d.getNome(), d.getFabricante(),
                    Planilha.simNao(d.getAleatorio()), Planilha.dataHora(d.getVistoEm())));
        }
        auditoriaService.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "inventario_topologia",
                "unidade", t.getUnidade() == null ? "" : t.getUnidade(), "linhas", equipamentos.size()));
        return List.of(
                new Planilha.Aba("Equipamentos", List.of("Equipamento", "Tipo", "IP", "Usuário", "Ligado em", "Porta", "Estado",
                        "Monitor", "De outra unidade", "Visto em"), equipamentos),
                new Planilha.Aba("Desconhecidos", List.of("Switch", "Porta", "MAC", "IP", "Nome", "Fabricante", "MAC aleatório",
                        "Visto em"), desconhecidos));
    }

    // ================================================================================================ apoio

    /** O link principal da unidade e o estado dele */
    private TopologiaVOs.Estado link(Long unidadeId) {
        if (unidadeId == null) {
            return null;
        }
        List<Map<String, Object>> l = jdbcTemplate.queryForList("SELECT nome, estado FROM monitor.monitor WHERE deleted = 0 AND ativo"
                + " AND unidade_id = ? AND papel = 'principal' ORDER BY id LIMIT 1", unidadeId);
        if (l.isEmpty()) {
            return null;
        }
        TopologiaVOs.Estado e = new TopologiaVOs.Estado();
        e.setOrigem((String) l.get(0).get("nome"));
        e.setEstado(l.get(0).get("estado") == null ? null : ((Number) l.get(0).get("estado")).intValue());
        return e;
    }

    /** Fica o estado mais grave entre os monitores do equipamento */
    static void aplicar(TopologiaVOs.No n, Integer estado, String origem) {
        if (n == null) {
            return;
        }
        TopologiaVOs.Estado atual = n.getEstado();
        if (atual == null || gravidade(estado) < gravidade(atual.getEstado())) {
            TopologiaVOs.Estado e = new TopologiaVOs.Estado();
            e.setEstado(estado);
            e.setOrigem(origem);
            n.setEstado(e);
        }
    }

    private static int gravidade(Integer estado) {
        int i = estado == null ? -1 : GRAVIDADE.indexOf(estado);
        return i < 0 ? GRAVIDADE.size() : i;
    }

    private static void enderecos(Long id, String nome, String ip, String ips, Map<String, Long> porIp, Map<String, Long> porNome) {
        if (ip != null && !ip.isBlank()) {
            porIp.putIfAbsent(ip.trim().toLowerCase(Locale.ROOT), id);
        }
        if (ips != null) {
            for (String i : ips.split(",")) {
                if (!i.isBlank()) {
                    porIp.putIfAbsent(i.trim().toLowerCase(Locale.ROOT), id);
                }
            }
        }
        String n = Topologia.normalizarNome(nome);
        if (n != null) {
            porNome.putIfAbsent(n, id);
        }
    }

}
