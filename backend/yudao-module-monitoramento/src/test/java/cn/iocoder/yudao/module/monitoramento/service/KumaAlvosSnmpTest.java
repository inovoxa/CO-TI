package cn.iocoder.yudao.module.monitoramento.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KumaAlvosSnmpTest {

    @Test
    void ipDoHostDoMonitor() {
        assertEquals("10.0.250.1", KumaAlvosSnmp.ip(" 10.0.250.1 "));
        assertEquals("127.0.0.1", KumaAlvosSnmp.ip("localhost"));
        assertNull(KumaAlvosSnmp.ip(null));
        assertNull(KumaAlvosSnmp.ip(""));
        assertNull(KumaAlvosSnmp.ip("null"));
        assertNull(KumaAlvosSnmp.ip("http://10.0.0.1/"));
        assertNull(KumaAlvosSnmp.ip("nao-existe-coti.invalid"));
    }

}
