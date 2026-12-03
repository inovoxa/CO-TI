package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Patrimônio repetido: a mesma etiqueta digitada de jeitos diferentes conta como repetida. */
class ConsistenciaPatrimonioTest {

    @Test
    void ignoraEspacosZerosAEsquerdaECaixa() {
        String base = ConsistenciaInventarioService.chavePatrimonio("123");
        assertEquals(base, ConsistenciaInventarioService.chavePatrimonio(" 00123 "));
        assertEquals(base, ConsistenciaInventarioService.chavePatrimonio("1 23"));
        assertEquals(ConsistenciaInventarioService.chavePatrimonio("pm-0042"), ConsistenciaInventarioService.chavePatrimonio("PM-0042"));
    }

    @Test
    void numerosDiferentesNaoSeConfundem() {
        assertNotEquals(ConsistenciaInventarioService.chavePatrimonio("1230"), ConsistenciaInventarioService.chavePatrimonio("123"));
        // só zeros continua sendo uma etiqueta ("0"), não some
        assertEquals("0", ConsistenciaInventarioService.chavePatrimonio("000"));
    }
}
