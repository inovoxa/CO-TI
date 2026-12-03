package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Regras do plano de renovação: substituir só o que não dá para melhorar. */
class RenovacaoInventarioTest {

    private static RenovacaoInventarioService.Avaliacao av(Integer mb, String disco, boolean semSuporte) {
        return RenovacaoInventarioService.avaliar(mb, disco, semSuporte);
    }

    @Test
    void ate4GbSubstitui() {
        assertEquals("substituir", av(4096, "ssd", false).acao());
        // 3,9 GB informados numa máquina de 4 GB (vídeo compartilhado) também
        assertEquals("substituir", av(3994, "ssd", false).acao());
    }

    @Test
    void semSuporteComPoucaMemoriaSubstitui() {
        assertEquals("substituir", av(6144, "ssd", true).acao());
        // com 8 GB dá para atualizar o sistema
        RenovacaoInventarioService.Avaliacao a = av(8192, "ssd", true);
        assertEquals("melhorar", a.acao());
        assertTrue(a.sistema());
    }

    @Test
    void hdEMemoriaViramMelhorias() {
        RenovacaoInventarioService.Avaliacao a = av(6144, "hdd", false);
        assertEquals("melhorar", a.acao());
        assertTrue(a.ssd());
        assertTrue(a.memoria());
        assertFalse(a.sistema());
        // 7,8 GB informados contam como 8 GB
        assertFalse(av(7987, "ssd", false).memoria());
    }

    @Test
    void maquinaBoaOuSemDadosFicaFora() {
        assertEquals("ok", av(16384, "ssd", false).acao());
        assertEquals("ok", av(null, null, false).acao());
        assertEquals("ok", av(8192, "misto", false).acao());
    }
}
