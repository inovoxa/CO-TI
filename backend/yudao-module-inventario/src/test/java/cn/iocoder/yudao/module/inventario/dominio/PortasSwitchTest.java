package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PortasSwitchTest {

    @Test
    void macsPorPortaComVlanENomeDaInterface() {
        Map<String, Map<String, String>> t = new HashMap<>();
        // porta da bridge → ifIndex
        t.put(PortasSwitch.BASE_PORTA_IFINDEX, Map.of("1", "10101", "2", "10102", "24", "10124"));
        t.put(PortasSwitch.IF_NOME, Map.of("10101", "Gi1/0/1", "10102", "Gi1/0/2", "10124", "Gi1/0/24"));
        Map<String, String> q = new LinkedHashMap<>();
        q.put("10.200.31.119.11.34.51", "1");      // C8:1F:77:0B:22:33 na VLAN 10, porta 1
        q.put("20.164.187.109.18.52.86", "2");     // A4:BB:6D:12:34:56 na VLAN 20, porta 2
        q.put("10.1.0.94.0.0.1", "2");             // multicast: fora
        for (int i = 1; i <= 30; i++) {          // 30 MACs na 24: porta de subida
            q.put("10.0.80.95.0.0." + i, "24");
        }
        t.put(PortasSwitch.QFDB_PORTA, q);
        // o BRIDGE simples repete um MAC já visto: não duplica
        t.put(PortasSwitch.FDB_PORTA, Map.of("164.187.109.18.52.86", "2"));

        PortasSwitch.Resultado r = PortasSwitch.interpretar(t, Map.of());
        PortasSwitch.PortaMac pc = r.macs().stream().filter(m -> m.mac().equals("A4:BB:6D:12:34:56")).findFirst().orElseThrow();
        assertEquals("Gi1/0/2", pc.porta());
        assertEquals(20, pc.vlan());
        assertEquals(1, pc.macsNaPorta());
        assertEquals(1, r.macs().stream().filter(m -> m.mac().equals("A4:BB:6D:12:34:56")).count());
        assertTrue(r.macs().stream().noneMatch(m -> m.mac().startsWith("01:")), "multicast fora");
        assertEquals(30, r.macs().stream().filter(m -> m.porta().equals("Gi1/0/24")).findFirst().orElseThrow().macsNaPorta());
    }

    @Test
    void semIfNameUsaIfDescrOuONumeroDaPorta() {
        Map<String, Map<String, String>> t = new HashMap<>();
        t.put(PortasSwitch.FDB_PORTA, Map.of("0.21.101.170.187.204", "5", "0.21.101.170.187.205", "7"));
        PortasSwitch.Resultado r = PortasSwitch.interpretar(t, Map.of("5", "Port 5"));
        assertEquals("Port 5", r.macs().get(0).porta());
        assertEquals("porta 7", r.macs().get(1).porta());
        assertEquals("00:15:65:AA:BB:CC", r.macs().get(0).mac());
    }

    @Test
    void vizinhosLldp() {
        Map<String, Map<String, String>> t = new HashMap<>();
        t.put(PortasSwitch.LLDP_REM_NOME, Map.of("0.24.1", "SW-UBS-ACESSO", "0.3.1", "AP-RECEPCAO"));
        t.put(PortasSwitch.LLDP_REM_PORTA_DESCR, Map.of("0.24.1", "GigabitEthernet1/0/48"));
        t.put(PortasSwitch.LLDP_LOC_PORTA_DESCR, Map.of("24", "Gi1/0/24"));
        t.put(PortasSwitch.IF_NOME, Map.of("3", "Gi1/0/3"));
        PortasSwitch.Resultado r = PortasSwitch.interpretar(t, Map.of());
        assertEquals(List.of("Gi1/0/24", "Gi1/0/3"), r.vizinhos().stream().map(PortasSwitch.Vizinho::porta).toList());
        PortasSwitch.Vizinho sw = r.vizinhos().get(0);
        assertEquals("SW-UBS-ACESSO", sw.nome());
        assertEquals("GigabitEthernet1/0/48", sw.portaRemota());
    }

    @Test
    void apUbiquitiQueDizSerLinuxEhRede() {
        Map<String, String> v = new HashMap<>();
        v.put(SnmpLeitura.SYS_DESCR, "Linux 4.4.153 #1 SMP Fri Nov 8 05:05:05 UTC 2024 mips");
        v.put(SnmpLeitura.SYS_OBJECT_ID, ".1.3.6.1.4.1.41112.1.6");
        SnmpLeitura.Resultado r = SnmpLeitura.interpretar("10.0.250.10", new SnmpLeitura.Dados(v, Map.of()));
        assertEquals("rede", r.resumo().tipo());
        assertEquals("Ubiquiti", r.resumo().fabricante());

        // Linux de fabricante qualquer (net-snmp) continua servidor
        v.put(SnmpLeitura.SYS_OBJECT_ID, ".1.3.6.1.4.1.8072.3.2.10");
        assertEquals("servidor", SnmpLeitura.interpretar("10.0.0.5", new SnmpLeitura.Dados(v, Map.of())).resumo().tipo());

        // telefone Cisco: o fabricante é de rede, mas a descrição diz telefone
        v.put(SnmpLeitura.SYS_DESCR, "Cisco IP Phone CP-8841");
        v.put(SnmpLeitura.SYS_OBJECT_ID, ".1.3.6.1.4.1.9.1.2234");
        assertEquals("telefone", SnmpLeitura.interpretar("10.0.0.6", new SnmpLeitura.Dados(v, Map.of())).resumo().tipo());
    }

}
