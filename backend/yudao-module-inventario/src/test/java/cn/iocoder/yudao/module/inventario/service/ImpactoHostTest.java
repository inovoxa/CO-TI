package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactoHostTest {

    @Test
    void hostDoAlvoDoMonitor() {
        assertEquals("srv-app01.pref.local", ImpactoService.hostDoAlvo("https://SRV-APP01.pref.local:8443/esus/login"));
        assertEquals("10.0.0.5", ImpactoService.hostDoAlvo("http://10.0.0.5"));
        assertEquals("10.0.0.5", ImpactoService.hostDoAlvo("10.0.0.5:3389"));
        assertEquals("10.0.0.5", ImpactoService.hostDoAlvo(" 10.0.0.5 "));
        assertEquals("fe80::1", ImpactoService.hostDoAlvo("fe80::1"));
        assertEquals("fe80::1", ImpactoService.hostDoAlvo("http://[fe80::1]:80/"));
        assertNull(ImpactoService.hostDoAlvo(""));
        assertNull(ImpactoService.hostDoAlvo(null));
        assertNull(ImpactoService.hostDoAlvo("http://exemplo com espaço%"));
    }

}
