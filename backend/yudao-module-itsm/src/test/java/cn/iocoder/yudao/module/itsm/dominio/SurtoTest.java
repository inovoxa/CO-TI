package cn.iocoder.yudao.module.itsm.dominio;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SurtoTest {

    private static Surto.Chamado c(long id, Long unidade, Long categoria, String titulo) {
        return new Surto.Chamado(id, unidade, categoria, titulo);
    }

    @Test
    void mesmaUnidadeMesmaCategoriaAgrupa() {
        List<List<Surto.Chamado>> g = Surto.agrupar(List.of(c(1, 10L, 5L, "Sem internet"), c(2, 10L, 5L, "Rede caiu"),
                c(3, 10L, 5L, "Não abre o sistema"), c(4, 20L, 5L, "Sem internet")), 3);
        assertEquals(1, g.size());
        assertEquals(List.of(1L, 2L, 3L), g.get(0).stream().map(Surto.Chamado::id).toList());
    }

    @Test
    void unidadesDiferentesNaoAgrupam() {
        assertTrue(Surto.agrupar(List.of(c(1, 10L, 5L, "a"), c(2, 20L, 5L, "a"), c(3, 30L, 5L, "a")), 3).isEmpty());
    }

    @Test
    void categoriasDiferentesNaoAgrupam() {
        assertTrue(Surto.agrupar(List.of(c(1, 10L, 5L, "Impressora"), c(2, 10L, 6L, "Impressora"),
                c(3, 10L, 7L, "Impressora")), 3).isEmpty());
    }

    @Test
    void semCategoriaAgrupaPeloTitulo() {
        List<List<Surto.Chamado>> g = Surto.agrupar(List.of(c(1, 10L, null, "Internet caiu na recepção"),
                c(2, 10L, null, "Estou sem internet"), c(3, 10L, 5L, "INTERNET lenta"),
                c(4, 10L, null, "Trocar toner da impressora")), 3);
        assertEquals(1, g.size());
        assertEquals(List.of(1L, 2L, 3L), g.get(0).stream().map(Surto.Chamado::id).toList());
    }

    @Test
    void palavrasComunsNaoContam() {
        assertTrue(Surto.agrupar(List.of(c(1, 10L, null, "Problema urgente no computador"),
                c(2, 10L, null, "Problema urgente com telefone"), c(3, 10L, null, "Problema urgente na impressora")), 3)
                .isEmpty());
    }

    @Test
    void semUnidadeFicaDeFora() {
        assertTrue(Surto.agrupar(List.of(c(1, null, 5L, "a"), c(2, null, 5L, "a"), c(3, null, 5L, "a")), 3).isEmpty());
    }

}
