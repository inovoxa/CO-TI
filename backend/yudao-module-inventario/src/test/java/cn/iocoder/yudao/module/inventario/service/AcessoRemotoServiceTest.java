package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AcessoRemotoServiceTest {

    @Test
    void faixasUmaPorLinhaSemRepetir() {
        assertEquals("10.20.0.0/16\n10.30.1.0/24", AcessoRemotoService.normalizarFaixas("10.20.0.0/16, 10.30.1.0/24;10.20.0.0/16"));
        assertNull(AcessoRemotoService.normalizarFaixas("  "));
    }

    @Test
    void recusaFaixaQueNaoEFaixa() {
        assertThrows(ServiceException.class, () -> AcessoRemotoService.normalizarFaixas("10.0.0.0/40"));
        assertThrows(ServiceException.class, () -> AcessoRemotoService.normalizarFaixas("prefeitura"));
    }

    @Test
    void ticketGuardadoSoPeloHash() {
        String h = AcessoRemotoService.hash("abc");
        assertEquals(64, h.length());
        assertNotEquals("abc", h);
    }

}
