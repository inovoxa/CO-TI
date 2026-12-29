package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UsuarioDoLoginTest {

    @Test
    void loginSemDominioEmMinusculas() {
        assertEquals("maria.souza", UsuarioDoLogin.limpo("PMA\\Maria.Souza"));
        assertEquals("maria", UsuarioDoLogin.limpo(" maria@pma.local "));
        assertEquals("joao", UsuarioDoLogin.limpo("JOAO"));
        // o agente OCS manda com barra normal
        assertEquals("dhasena", UsuarioDoLogin.limpo("PMA/DHASena"));
        assertEquals("DHASena", cn.iocoder.yudao.module.inventario.dominio.Normalizacao.usuario("PMA/DHASena"));
        assertNull(UsuarioDoLogin.limpo("PMA\\"));
        assertNull(UsuarioDoLogin.limpo(null));
    }

}
