package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FabricanteMacTest {

    @Test
    void reconheceTelefonePeloComecoDoMac() {
        FabricanteMac.Info a = FabricanteMac.de("00:1B:4F:12:34:56");
        assertEquals("Avaya", a.fabricante());
        assertEquals("telefone", a.tipo());
        // minúsculo e com hífen, como alguns equipamentos mandam
        assertEquals("Yealink", FabricanteMac.de("00-15-65-ab-cd-ef").fabricante());
    }

    @Test
    void fabricanteQueFazOutrasCoisasNaoSugereTipo() {
        FabricanteMac.Info i = FabricanteMac.de("00:1A:3F:00:00:01");
        assertEquals("Intelbras", i.fabricante());
        assertNull(i.tipo());
    }

    @Test
    void macDesconhecidoOuInvalido() {
        assertNull(FabricanteMac.de("AA:BB:CC:00:00:01"));
        assertNull(FabricanteMac.de(null));
        assertNull(FabricanteMac.de("00:1B"));
        assertNull(FabricanteMac.de("ZZ:1B:4F:12:34:56"));
    }

    @Test
    void snmpSemPalavraDeTelefoneUsaOMac() {
        // descrição sem "phone"/"SIP"/"VoIP" e sem sysObjectID conhecido: o MAC Avaya decide
        Map<String, String> v = new HashMap<>();
        v.put(SnmpLeitura.SYS_DESCR, "9608G H.323 6.8.5");
        Map<String, Map<String, String>> t = new HashMap<>();
        t.put(SnmpLeitura.IF_DESCR, Map.of("1", "eth0"));
        t.put(SnmpLeitura.IF_MAC, Map.of("1", "c8:1f:ea:b9:11:dd"));
        SnmpLeitura.Resultado r = SnmpLeitura.interpretar("172.21.9.100", new SnmpLeitura.Dados(v, t));
        assertEquals("telefone", r.resumo().tipo());
        assertEquals("Avaya", r.resumo().fabricante());
        assertEquals("9608G H.323 6.8.5", r.resumo().modelo());

        // MAC de fabricante sem tipo (Intelbras): continua "outro", só ganha o fabricante
        t.put(SnmpLeitura.IF_MAC, Map.of("1", "00:1a:3f:00:00:01"));
        SnmpLeitura.Resultado i = SnmpLeitura.interpretar("172.21.9.101", new SnmpLeitura.Dados(v, t));
        assertEquals("outro", i.resumo().tipo());
        assertEquals("Intelbras", i.resumo().fabricante());
    }

    @Test
    void firmwarePeloEntityMibOuPelaDescricao() {
        Map<String, String> v = new HashMap<>();
        v.put(SnmpLeitura.ENT_SOFTWARE, "15.2(7)E2");
        assertEquals("15.2(7)E2", SnmpLeitura.firmware(new SnmpLeitura.Dados(v, Map.of()), "Cisco IOS Software"));
        SnmpLeitura.Dados vazio = new SnmpLeitura.Dados(Map.of(), Map.of());
        assertEquals("1.10", SnmpLeitura.firmware(vazio, "Brother NC-8300h, Firmware Ver.1.10  (16.02.26),MID 8C5-F21,FID 2"));
        assertEquals("JSI24090012", SnmpLeitura.firmware(vazio,
                "HP ETHERNET MULTI-ENVIRONMENT,ROM none,JETDIRECT,JD153,EEPROM JSI24090012,CIDATE 06/17/2024"));
        assertEquals("15.2(7)E2", SnmpLeitura.firmware(vazio, "Cisco IOS Software, C2960X Software, Version 15.2(7)E2, RELEASE"));
        assertNull(SnmpLeitura.firmware(vazio, "EPSON Built-in 11b/g/n Print Server"));
        assertNull(SnmpLeitura.firmware(vazio, null));
    }

    @Test
    void prefixosDeTelefoneSaoValidosParaSql() {
        var p = FabricanteMac.prefixosDoTipo("telefone");
        assertTrue(p.contains("00:1B:4F"));
        assertFalse(p.contains("00:1A:3F"));
        assertTrue(p.stream().allMatch(x -> x.matches("[0-9A-F]{2}(:[0-9A-F]{2}){2}")));
    }

}
