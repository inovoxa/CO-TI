package cn.iocoder.yudao.module.assistente.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChamadosParecidosTest {

    private static final LocalDateTime HOJE = LocalDateTime.of(2026, 12, 9, 10, 0);

    private static ChamadosParecidos.Candidato c(long id, String titulo, Long categoria, int diasAtras) {
        return new ChamadosParecidos.Candidato(id, titulo, categoria, HOJE.minusDays(diasAtras));
    }

    @Test
    void juntaVariacoesDaMesmaPalavra() {
        List<ChamadosParecidos.Candidato> r = ChamadosParecidos.melhores("Impressora do setor não imprime", null,
                List.of(c(1, "Impressão falhando, nada imprimindo", null, 3), c(2, "Troca de mouse", null, 1)), 3);
        assertEquals(List.of(1L), r.stream().map(ChamadosParecidos.Candidato::id).toList());
    }

    @Test
    void umaPalavraSoBastaComMesmaCategoriaETituloCurto() {
        List<ChamadosParecidos.Candidato> r = ChamadosParecidos.melhores("Sem internet", 7L,
                List.of(c(1, "Internet lenta na recepção", 7L, 2), c(2, "Internet caiu", 9L, 1)), 3);
        assertEquals(List.of(1L), r.stream().map(ChamadosParecidos.Candidato::id).toList());
    }

    @Test
    void maisPalavrasEmComumVemPrimeiroDepoisCategoriaDepoisMaisRecente() {
        List<ChamadosParecidos.Candidato> r = ChamadosParecidos.melhores("Outlook não abre email da prefeitura", 5L,
                List.of(c(1, "Outlook email", 9L, 1), c(2, "Outlook email", 5L, 10), c(3, "Outlook email prefeitura", 9L, 30),
                        c(4, "Outlook email", 5L, 2)), 3);
        assertEquals(List.of(3L, 4L, 2L), r.stream().map(ChamadosParecidos.Candidato::id).toList());
    }

    @Test
    void tituloSemPalavrasUteisNaoTrazNada() {
        assertTrue(ChamadosParecidos.melhores("ajuda", null, List.of(c(1, "ajuda", null, 1)), 3).isEmpty());
    }

}
