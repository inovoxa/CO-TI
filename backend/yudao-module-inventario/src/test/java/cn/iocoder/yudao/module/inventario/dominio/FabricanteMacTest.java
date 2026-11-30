package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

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
    void prefixosDeTelefoneSaoValidosParaSql() {
        var p = FabricanteMac.prefixosDoTipo("telefone");
        assertTrue(p.contains("00:1B:4F"));
        assertFalse(p.contains("00:1A:3F"));
        assertTrue(p.stream().allMatch(x -> x.matches("[0-9A-F]{2}(:[0-9A-F]{2}){2}")));
    }

}
