package cn.iocoder.yudao.module.inventario.service;

import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** O texto do relatório mensal: o modelo de e-mail usa estas variáveis (V111). */
class RelatorioMensalUnidadeTest {

    private static RenovacaoInventarioService.Resultado renovacao(long substituir, long melhorar) {
        RenovacaoInventarioService.Resultado r = new RenovacaoInventarioService.Resultado();
        r.setSubstituir(substituir);
        r.setMelhorar(melhorar);
        return r;
    }

    @Test
    void mesEPorcentagensEmPortugues() {
        Map<String, String> v = RelatorioMensalUnidadeService.texto("UPA Central", YearMonth.of(2026, 11),
                new RelatorioMensalUnidadeService.Numeros(12, 10, 9, 10, 3, 715, 5, 40, 6), renovacao(4, 11));
        assertEquals("novembro de 2026", v.get("mes"));
        assertEquals("90,0% (9 de 10)", v.get("chamados.sla"));
        assertEquals("99,3%", v.get("links.disponibilidade"));
        assertEquals("5", v.get("links.horas_fora"));
        assertEquals("40", v.get("computadores.em_uso"));
        assertEquals("4", v.get("renovacao.substituir"));
    }

    @Test
    void semDadosNaoDividePorZero() {
        Map<String, String> v = RelatorioMensalUnidadeService.texto("UBS Nova", YearMonth.of(2026, 1),
                new RelatorioMensalUnidadeService.Numeros(0, 0, 0, 0, 0, 0, 0, 0, 0), null);
        assertEquals("sem chamados com prazo solucionados no mês", v.get("chamados.sla"));
        assertEquals("sem link principal monitorado", v.get("links.disponibilidade"));
        assertEquals("0", v.get("renovacao.melhorar"));
    }

    @Test
    void todasAsVariaveisDoModeloSaoPreenchidas() {
        Map<String, String> v = RelatorioMensalUnidadeService.texto("X", YearMonth.of(2026, 5),
                new RelatorioMensalUnidadeService.Numeros(1, 1, 1, 1, 1, 1, 1, 1, 1), renovacao(1, 1));
        for (String chave : new String[]{"unidade.nome", "mes", "chamados.abertos", "chamados.solucionados", "chamados.sla",
                "chamados.em_aberto", "links.disponibilidade", "links.horas_fora", "computadores.em_uso", "computadores.sem_suporte",
                "renovacao.substituir", "renovacao.melhorar"}) {
            assertNotNull(v.get(chave), chave);
        }
    }
}
