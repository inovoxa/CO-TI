package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.inventario.controller.admin.vo.TopologiaVOs;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TopologiaPosicaoTest {

    @Test
    void chaveNormalizada() {
        assertEquals("link", TopologiaPosicaoService.chave(" link "));
        assertEquals("a:42", TopologiaPosicaoService.chave("a:042"));
        assertEquals("g:7:desktop", TopologiaPosicaoService.chave("g:7:desktop"));
        assertEquals("g:7:desconhecidos", TopologiaPosicaoService.chave("g:7:desconhecidos"));
        assertEquals("d:7:DA:A1:19:5C:00:01", TopologiaPosicaoService.chave("d:7:da-a1-19-5c-00-01"));
    }

    @Test
    void chaveQueNaoEDeNenhumElementoERecusada() {
        assertNull(TopologiaPosicaoService.chave(null));
        assertNull(TopologiaPosicaoService.chave("a:"));
        assertNull(TopologiaPosicaoService.chave("a:12; DROP"));
        assertNull(TopologiaPosicaoService.chave("g:7:Desktop"));
        assertNull(TopologiaPosicaoService.chave("d:7:ZZ:A1:19:5C:00:01"));
        assertNull(TopologiaPosicaoService.chave("x:1"));
    }

    @Test
    void numeroDaPlanilhaAceitaVirgulaERecusaForaDoDesenho() {
        assertEquals(-35.5, TopologiaPosicaoService.numero("-35,5", "X"));
        assertEquals(120.0, TopologiaPosicaoService.numero(" 120 ", "X"));
        assertEquals(1.2, TopologiaPosicaoService.numero("1.23", "Y"));
        assertThrows(IllegalArgumentException.class, () -> TopologiaPosicaoService.numero("", "X"));
        assertThrows(IllegalArgumentException.class, () -> TopologiaPosicaoService.numero("abc", "X"));
        assertThrows(IllegalArgumentException.class, () -> TopologiaPosicaoService.numero("2000000", "X"));
        assertThrows(IllegalArgumentException.class, () -> TopologiaPosicaoService.numero("NaN", "X"));
    }

    @Test
    void nomesDosElementosDoDesenho() {
        TopologiaVOs.Topologia t = new TopologiaVOs.Topologia();
        t.setNos(List.of(no(1L, "SW-CORE", "rede", null), no(2L, "PC-01", "desktop", 1L)));
        TopologiaVOs.Desconhecido d = new TopologiaVOs.Desconhecido();
        d.setSwitchId(1L);
        d.setSwitchNome("SW-CORE");
        d.setMac("B8:27:EB:12:34:56");
        t.setDesconhecidos(List.of(d));

        Map<String, String> n = TopologiaPosicaoService.nomes(t);

        assertEquals("Link principal", n.get("link"));
        assertEquals("PC-01", n.get("a:2"));
        assertTrue(n.get("g:1:desktop").contains("SW-CORE"));
        assertTrue(n.containsKey("g:1:desconhecidos"));
        assertTrue(n.containsKey("d:1:B8:27:EB:12:34:56"));
        assertFalse(n.containsKey("g:2:desktop"));
    }

    private static TopologiaVOs.No no(Long id, String nome, String tipo, Long pai) {
        TopologiaVOs.No n = new TopologiaVOs.No();
        n.setId(id);
        n.setNome(nome);
        n.setTipo(tipo);
        n.setPaiId(pai);
        return n;
    }

}
