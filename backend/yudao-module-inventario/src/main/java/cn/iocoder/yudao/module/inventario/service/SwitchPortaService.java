package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.dominio.PortasSwitch;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Portas dos switches (cmdb.switch_porta): grava o que o SNMP leu de cada switch e responde "em que porta está esta
 * máquina" e "o que está ligado em cada porta deste switch".
 */
@Service
public class SwitchPortaService {

    /** Porta com mais MACs que isto é de subida (outro switch em cascata): não serve como "a porta da máquina" */
    static final int MAXIMO_MACS_PORTA_DE_ACESSO = 24;

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** Troca o que estava guardado do switch pelo que acabou de ser lido. */
    @Transactional(rollbackFor = Exception.class)
    public void gravar(Long switchId, PortasSwitch.Resultado r) {
        jdbcTemplate.update("DELETE FROM cmdb.switch_porta WHERE switch_id = ?", switchId);
        Timestamp agora = Timestamp.valueOf(LocalDateTime.now());
        List<Object[]> linhas = new ArrayList<>();
        for (PortasSwitch.PortaMac m : r.macs()) {
            linhas.add(new Object[]{switchId, cortar(m.porta(), 100), m.ifIndex(), "mac", m.mac(), m.vlan(), null, null, m.macsNaPorta(), agora});
        }
        for (PortasSwitch.Vizinho v : r.vizinhos()) {
            linhas.add(new Object[]{switchId, cortar(v.porta(), 100), null, "lldp", null, null, cortar(v.nome(), 255),
                    cortar(v.portaRemota(), 255), null, agora});
        }
        if (!linhas.isEmpty()) {
            jdbcTemplate.batchUpdate("INSERT INTO cmdb.switch_porta (switch_id, porta, if_index, tipo, mac, vlan, vizinho, vizinho_porta,"
                    + " macs_na_porta, visto_em) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", linhas);
        }
    }

    /**
     * Onde o ativo está ligado (pelos MACs dele) e, se ele mesmo é switch, o que está em cada porta. O alcance de dados
     * vem de quem abriu a ficha: aqui só entra o ID que a tela já pôde ver.
     */
    public AtivoVOs.Conexao conexao(Long ativoId) {
        AtivoVOs.Conexao res = new AtivoVOs.Conexao();
        // ---- em que porta está: o MAC na porta com menos MACs (a de acesso, não a de subida)
        List<Map<String, Object>> onde = jdbcTemplate.queryForList(
                "SELECT p.switch_id, s.nome AS switch_nome, s.ip AS switch_ip, p.porta, p.vlan, p.macs_na_porta, p.visto_em"
                        + " FROM cmdb.switch_porta p JOIN cmdb.ativo s ON s.id = p.switch_id AND s.deleted = 0"
                        + " WHERE p.tipo = 'mac' AND p.switch_id <> ? AND p.mac IN (" + MACS_DO_ATIVO + ")"
                        + " ORDER BY p.macs_na_porta, p.visto_em DESC LIMIT 1", ativoId, ativoId, ativoId);
        if (!onde.isEmpty()) {
            Map<String, Object> o = onde.get(0);
            AtivoVOs.Conexao.Porta p = new AtivoVOs.Conexao.Porta();
            p.setSwitchId(((Number) o.get("switch_id")).longValue());
            p.setSwitchNome((String) o.get("switch_nome"));
            p.setSwitchIp((String) o.get("switch_ip"));
            p.setPorta((String) o.get("porta"));
            p.setVlan(o.get("vlan") == null ? null : ((Number) o.get("vlan")).intValue());
            int n = o.get("macs_na_porta") == null ? 0 : ((Number) o.get("macs_na_porta")).intValue();
            p.setMacsNaPorta(n);
            p.setSubida(n > MAXIMO_MACS_PORTA_DE_ACESSO);
            p.setVistoEm(o.get("visto_em") == null ? null : ((Timestamp) o.get("visto_em")).toLocalDateTime());
            res.setConectadoEm(p);
        }

        // ---- se é switch: cada porta com os equipamentos (reconhecidos pelo MAC) e os vizinhos LLDP
        List<Map<String, Object>> linhas = jdbcTemplate.queryForList(
                "SELECT p.porta, p.if_index, p.tipo, p.mac, p.vlan, p.vizinho, p.vizinho_porta, p.macs_na_porta,"
                        + " (SELECT a.id FROM cmdb.ativo a WHERE a.deleted = 0 AND (upper(a.mac) = p.mac OR EXISTS (SELECT 1 FROM"
                        + " cmdb.ativo_componente c WHERE c.ativo_id = a.id AND c.deleted = 0 AND c.tipo = 'rede'"
                        + " AND upper(left(c.chave, 17)) = p.mac)) ORDER BY a.id LIMIT 1) AS ativo_id"
                        + " FROM cmdb.switch_porta p WHERE p.switch_id = ? ORDER BY p.if_index NULLS LAST, p.porta, p.tipo, p.mac", ativoId);
        Set<Long> ids = new HashSet<>();
        linhas.forEach(l -> {
            if (l.get("ativo_id") != null) {
                ids.add(((Number) l.get("ativo_id")).longValue());
            }
        });
        Map<Long, String[]> ativos = new HashMap<>();
        if (!ids.isEmpty()) {
            jdbcTemplate.query("SELECT id, nome, tipo FROM cmdb.ativo WHERE id = ANY (?)",
                    ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", ids.toArray())),
                    rs -> {
                        ativos.put(rs.getLong(1), new String[]{rs.getString(2), rs.getString(3)});
                    });
        }
        for (Map<String, Object> l : linhas) {
            AtivoVOs.Conexao.Item i = new AtivoVOs.Conexao.Item();
            i.setPorta((String) l.get("porta"));
            i.setTipo((String) l.get("tipo"));
            i.setMac((String) l.get("mac"));
            i.setVlan(l.get("vlan") == null ? null : ((Number) l.get("vlan")).intValue());
            i.setVizinho((String) l.get("vizinho"));
            i.setVizinhoPorta((String) l.get("vizinho_porta"));
            i.setMacsNaPorta(l.get("macs_na_porta") == null ? null : ((Number) l.get("macs_na_porta")).intValue());
            if (l.get("ativo_id") != null) {
                Long id = ((Number) l.get("ativo_id")).longValue();
                i.setAtivoId(id);
                String[] a = ativos.get(id);
                if (a != null) {
                    i.setAtivoNome(a[0]);
                    i.setAtivoTipo(a[1]);
                }
            }
            res.getPortas().add(i);
        }
        return res;
    }

    /** MACs do ativo: o principal e os das placas de rede (a chave da placa começa pelo MAC) */
    private static final String MACS_DO_ATIVO = "SELECT upper(a.mac) FROM cmdb.ativo a WHERE a.id = ? AND a.mac IS NOT NULL"
            + " UNION SELECT upper(left(c.chave, 17)) FROM cmdb.ativo_componente c WHERE c.ativo_id = ? AND c.deleted = 0 AND c.tipo = 'rede'";

    private static String cortar(String s, int max) {
        return s == null ? null : s.length() > max ? s.substring(0, max) : s;
    }

}
