package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

import java.util.List;

import static cn.iocoder.yudao.module.inventario.dominio.NotaSeguranca.Risco.*;
import static org.junit.jupiter.api.Assertions.*;

class NotaSegurancaTest {

    @Test
    void maquinaSemRiscoTemNotaCem() {
        var r = NotaSeguranca.riscos(new NotaSeguranca.Fatos("ok", true, false, false, false, false, false));
        assertTrue(r.isEmpty());
        assertEquals(100, NotaSeguranca.nota(r));
        assertEquals("boa", NotaSeguranca.faixa(100));
    }

    @Test
    void cadaRiscoTiraSeuPesoUmaVez() {
        var r = NotaSeguranca.riscos(new NotaSeguranca.Fatos("ausente", true, true, true, false, true, false));
        assertEquals(List.of(ANTIVIRUS_AUSENTE, SISTEMA_SEM_SUPORTE, SOFTWARE_SUSPEITO, SOFTWARE_DESATUALIZADO), r);
        assertEquals(5, NotaSeguranca.nota(r));
        assertEquals("critica", NotaSeguranca.faixa(5));
    }

    @Test
    void naoFicaNegativa() {
        var r = NotaSeguranca.riscos(new NotaSeguranca.Fatos("ausente", true, true, true, true, true, true));
        assertEquals(0, NotaSeguranca.nota(r));
    }

    @Test
    void semAgenteNaoContaAntivirusNemComunicacao() {
        var r = NotaSeguranca.riscos(new NotaSeguranca.Fatos("ausente", false, false, false, false, false, true));
        assertTrue(r.isEmpty(), "ativo cadastrado à mão não informa antivírus nem contato");
    }

    @Test
    void faixas() {
        assertEquals("boa", NotaSeguranca.faixa(80));
        assertEquals("atencao", NotaSeguranca.faixa(79));
        assertEquals("atencao", NotaSeguranca.faixa(50));
        assertEquals("critica", NotaSeguranca.faixa(49));
    }

}
