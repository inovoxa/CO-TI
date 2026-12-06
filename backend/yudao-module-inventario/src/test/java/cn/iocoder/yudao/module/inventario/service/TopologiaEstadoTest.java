package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.inventario.controller.admin.vo.TopologiaVOs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TopologiaEstadoTest {

    @Test
    void ficaOEstadoMaisGrave() {
        TopologiaVOs.No n = new TopologiaVOs.No();
        TopologiaService.aplicar(n, 1, "Monitor A");
        assertEquals(1, n.getEstado().getEstado());
        TopologiaService.aplicar(n, 3, "Monitor B");          // manutenção pesa mais que no ar
        assertEquals(3, n.getEstado().getEstado());
        TopologiaService.aplicar(n, 0, "Kuma · SW");          // fora pesa mais que tudo
        assertEquals(0, n.getEstado().getEstado());
        assertEquals("Kuma · SW", n.getEstado().getOrigem());
        TopologiaService.aplicar(n, 2, "Monitor C");          // pendente não tira o fora
        assertEquals(0, n.getEstado().getEstado());
        TopologiaService.aplicar(null, 0, "nada");            // sem nó, nada acontece
    }

    @Test
    void semVerificacaoNaoEscondeUmEstadoConhecido() {
        TopologiaVOs.No n = new TopologiaVOs.No();
        TopologiaService.aplicar(n, null, "Kuma · ainda não verificou");
        TopologiaService.aplicar(n, 1, "Monitor A");
        assertEquals(1, n.getEstado().getEstado());
    }

}
