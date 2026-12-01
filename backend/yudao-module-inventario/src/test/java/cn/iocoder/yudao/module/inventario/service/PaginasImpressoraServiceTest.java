package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbLeituraPaginasMapper.Leitura;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PaginasImpressoraServiceTest {

    private static Leitura l(String dia, long paginas) {
        return new Leitura(1L, LocalDate.parse(dia), paginas);
    }

    @Test
    void mesEhAUltimaLeituraMenosAUltimaDoMesAnterior() {
        List<Leitura> x = List.of(l("2026-10-20", 1000), l("2026-10-31", 1200), l("2026-11-10", 1500), l("2026-11-29", 2100));
        assertEquals(900L, PaginasImpressoraService.doMes(x, YearMonth.of(2026, 11)));
        // outubro começou a ser lido no meio do mês: conta da primeira leitura dele
        assertEquals(200L, PaginasImpressoraService.doMes(x, YearMonth.of(2026, 10)));
    }

    @Test
    void semLeituraNoMesOuUmaSoLeituraNaoInventaNumero() {
        List<Leitura> x = List.of(l("2026-11-15", 5000));
        assertNull(PaginasImpressoraService.doMes(x, YearMonth.of(2026, 11)), "uma leitura só não mede nada");
        assertNull(PaginasImpressoraService.doMes(x, YearMonth.of(2026, 12)), "sem leitura em dezembro");
        assertNull(PaginasImpressoraService.doMes(List.of(), YearMonth.of(2026, 11)));
    }

    @Test
    void contadorQueVoltouFicaSemValor() {
        List<Leitura> x = List.of(l("2026-10-31", 80000), l("2026-11-20", 150));
        assertNull(PaginasImpressoraService.doMes(x, YearMonth.of(2026, 11)), "placa trocada ou contador zerado");
    }

    @Test
    void mesSemLeituraEntreOutrosSomaNoSeguinte() {
        // impressora desligada em novembro: dezembro mede desde a última de outubro
        List<Leitura> x = List.of(l("2026-10-31", 1000), l("2026-12-20", 1600));
        assertNull(PaginasImpressoraService.doMes(x, YearMonth.of(2026, 11)));
        assertEquals(600L, PaginasImpressoraService.doMes(x, YearMonth.of(2026, 12)));
    }

}
