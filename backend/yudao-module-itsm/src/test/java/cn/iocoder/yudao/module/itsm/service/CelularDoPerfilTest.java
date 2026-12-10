package cn.iocoder.yudao.module.itsm.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CelularDoPerfilTest {

    @Test
    void aceitaCelularComDddEmQualquerFormato() {
        assertEquals("16935685762", CelularDoPerfil.celular("(16) 93568-5762"));
        assertEquals("16935685762", CelularDoPerfil.celular("16935685762"));
        assertEquals("16935685762", CelularDoPerfil.celular("+55 16 93568-5762"));
    }

    @Test
    void recusaFixoSemDddOuVazio() {
        assertNull(CelularDoPerfil.celular("1633011234"));     // fixo (10 dígitos)
        assertNull(CelularDoPerfil.celular("935685762"));      // sem DDD
        assertNull(CelularDoPerfil.celular("16835685762"));    // 11 dígitos, mas não começa com 9
        assertNull(CelularDoPerfil.celular(""));
        assertNull(CelularDoPerfil.celular(null));
    }

}
