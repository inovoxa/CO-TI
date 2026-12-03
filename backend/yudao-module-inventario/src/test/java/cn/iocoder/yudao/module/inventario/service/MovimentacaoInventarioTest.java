package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Cada parte do sistema grava a troca de unidade de um jeito; o relatório precisa entender todos. */
class MovimentacaoInventarioTest {

    @Test
    void comoVemDoJeitoQueFoiGravado() {
        // agente: grava os números dos departamentos
        assertEquals("faixa", MovimentacaoInventarioService.como("campo", "42"));
        assertEquals("sem_faixa", MovimentacaoInventarioService.como("campo", "nenhuma (IP fora das faixas)"));
        // "Aplicar nos ativos agora" e voltar para a regra das faixas
        assertEquals("faixas_aplicadas", MovimentacaoInventarioService.como("manual", "UBS Centro (pela faixa de IP)"));
        assertEquals("sem_faixa", MovimentacaoInventarioService.como("manual", "nenhuma (nenhum IP numa faixa)"));
        // escolhida na tela
        assertEquals("manual", MovimentacaoInventarioService.como("manual", "UPA Central"));
    }

    @Test
    void nomeSemOComentarioDoHistorico() {
        assertEquals("UBS Centro", MovimentacaoInventarioService.limpo("UBS Centro (pela faixa de IP)"));
        assertNull(MovimentacaoInventarioService.limpo("nenhuma (IP fora das faixas)"));
        assertNull(MovimentacaoInventarioService.limpo(null));
    }

    @Test
    void numeroDoDepartamentoViraNome() {
        Map<Long, String> nomes = Map.of(42L, "UBS Centro");
        assertEquals("UBS Centro", UnidadeRedeService.textoDept("42", nomes));
        assertEquals("#7", UnidadeRedeService.textoDept("7", nomes));
        assertEquals("UPA Central", UnidadeRedeService.textoDept("UPA Central", nomes));
        assertNull(UnidadeRedeService.textoDept(null, nomes));
    }
}
