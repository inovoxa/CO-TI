package cn.iocoder.yudao.module.inventario.dominio;

import cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto.Comando;
import cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto.Programa;
import cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto.Roteador;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ComandoAcessoRemotoTest {

    @Test
    void tightVncComPortaESenha() {
        Comando c = ComandoAcessoRemoto.montar(Programa.TIGHTVNC, "10.20.1.5", 9876, null, "s3nh@", null);
        assertEquals("tightvnc", c.programa());
        assertEquals(List.of("-host=10.20.1.5", "-port=9876", "-password=s3nh@", "-scale=auto"), c.argumentos());
    }

    @Test
    void semSenhaOProgramaPedeNaTela() {
        Comando c = ComandoAcessoRemoto.montar(Programa.TIGHTVNC, "10.20.1.5", null, null, null, null);
        assertEquals(List.of("-host=10.20.1.5", "-port=5900", "-scale=auto"), c.argumentos());
    }

    @Test
    void realVncSoRecebeEnderecoEPorta() {
        Comando c = ComandoAcessoRemoto.montar(Programa.REALVNC, "10.20.1.5", 9890, null, "nao-vai", null);
        assertEquals(List.of("10.20.1.5::9890"), c.argumentos());
        assertFalse(Programa.REALVNC.aceitaSenha);
    }

    @Test
    void aspiaComRoteador() {
        Comando c = ComandoAcessoRemoto.montar(Programa.ASPIA, "10.0.5.9", null, "suporte", "x",
                new Roteador("10.0.100.80", 8060, "rot", "y"));
        List<String> a = c.argumentos();
        assertEquals(List.of("--address", "10.0.5.9", "--port", "8050", "--username", "suporte", "--password", "x"), a.subList(0, 8));
        assertTrue(a.containsAll(List.of("--router-address", "10.0.100.80", "--router-port", "8060", "--router-username", "rot",
                "--router-password", "y")));
    }

    @Test
    void rustDeskPorIdOuIpComPorta() {
        assertEquals(List.of("--connect", "123456789", "--password", "p"),
                ComandoAcessoRemoto.montar(Programa.RUSTDESK, "123456789", null, null, "p", null).argumentos());
        assertEquals(List.of("--connect", "10.1.1.1:21200"),
                ComandoAcessoRemoto.montar(Programa.RUSTDESK, "10.1.1.1", 21200, null, null, null).argumentos());
    }

    @Test
    void rdpLevaCredencialAParte() {
        Comando c = ComandoAcessoRemoto.montar(Programa.RDP, "pc-01.prefeitura.local", null, "PREF\\suporte", "z", null);
        assertEquals(List.of("/v:pc-01.prefeitura.local"), c.argumentos());
        assertEquals("PREF\\suporte", c.rdpUsuario());
        assertEquals("z", c.rdpSenha());
        assertEquals("pc-01.prefeitura.local", c.alvo());
    }

    @Test
    void recusaEnderecoUsuarioOuPortaQueViramOutroArgumento() {
        assertThrows(IllegalArgumentException.class, () -> ComandoAcessoRemoto.montar(Programa.TIGHTVNC, "10.0.0.1 -x", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> ComandoAcessoRemoto.montar(Programa.TIGHTVNC, "-host=1", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> ComandoAcessoRemoto.montar(Programa.ASPIA, "10.0.0.1", null, "a\" b", null, null));
        assertThrows(IllegalArgumentException.class, () -> ComandoAcessoRemoto.montar(Programa.ASPIA, "10.0.0.1", 70000, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> ComandoAcessoRemoto.montar(Programa.ASPIA, "10.0.0.1", null, null, "a\nb", null));
    }

    @Test
    void programaPelaChaveOuPeloNome() {
        assertEquals(Programa.ASPIA, Programa.de("aspia").orElseThrow());
        assertEquals(Programa.RUSTDESK, Programa.de("RustDesk").orElseThrow());
        assertEquals(Programa.RDP, Programa.de("Área de Trabalho Remota (RDP)").orElseThrow());
        assertTrue(Programa.de("anydesk").isEmpty());
    }

}
