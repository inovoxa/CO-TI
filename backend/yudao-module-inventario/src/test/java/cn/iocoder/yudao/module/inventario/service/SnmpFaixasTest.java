package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SnmpFaixasTest {

    @Test
    void ipsDasFaixasSemRedeEBroadcast() {
        List<String> ips = SnmpService.ipsDasFaixas("10.0.250.0/24\n10.0.251.10/32");
        assertEquals(255, ips.size());
        assertEquals("10.0.250.1", ips.get(0));
        assertEquals("10.0.250.254", ips.get(253));
        assertEquals("10.0.251.10", ips.get(254));
    }

    @Test
    void faixaGrandeDemaisOuInvalidaNaoEntra() {
        assertTrue(SnmpService.ipsDasFaixas("10.0.0.0/16").isEmpty(), "/16 passa do limite de /22");
        assertTrue(SnmpService.ipsDasFaixas("lixo").isEmpty());
        assertTrue(SnmpService.ipsDasFaixas(null).isEmpty());
        assertEquals(1022, SnmpService.ipsDasFaixas("10.1.0.0/22").size());
    }

}
