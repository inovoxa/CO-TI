package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** O link de acesso remoto é aberto pelo navegador: o modelo não pode virar código nem ler arquivo. */
class AcessoRemotoTest {

    @Test
    void aceitaLinkDePrograma() {
        assertNull(AcessoRemotoService.erroDoModelo("aspia://{ip}?session=desktop-manage"));
        assertNull(AcessoRemotoService.erroDoModelo("rdp://full%20address=s:{ip}"));
    }

    @Test
    void recusaEsquemasPerigososOuSemIp() {
        assertNotNull(AcessoRemotoService.erroDoModelo("javascript:alert({ip})"));
        assertNotNull(AcessoRemotoService.erroDoModelo("JavaScript:alert({ip})"));
        assertNotNull(AcessoRemotoService.erroDoModelo("data:text/html,{ip}"));
        assertNotNull(AcessoRemotoService.erroDoModelo("file:///c:/{ip}"));
        assertNotNull(AcessoRemotoService.erroDoModelo("https://site/{ip}"));
        assertNotNull(AcessoRemotoService.erroDoModelo("aspia://10.0.0.1"));   // sem {ip}
        assertNotNull(AcessoRemotoService.erroDoModelo("{ip}"));                // sem programa
    }

    @Test
    void montaComIpENomeCodificado() {
        assertEquals("aspia://10.0.15.23?nome=PC%20Recep%C3%A7%C3%A3o",
                AcessoRemotoService.montar("aspia://{ip}?nome={nome}", "10.0.15.23", "PC Recepção"));
    }
}
