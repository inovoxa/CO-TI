package cn.iocoder.yudao.module.logs.service;

import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RelatorioNavegacaoHtmlTest {

    @Test
    void geraOPdfDoFirewallComCabecalhoESemCaracteresQueQuebramOXml() throws Exception {
        NavegacaoService.Quem q = new NavegacaoService.Quem("172.21.9.178", "PC-SAUDE-01", 5L, "emauricio", 30L, "UPA Central");
        NavegacaoService.Resumo r = new NavegacaoService.Resumo(1200, 45, 80, 3, 600, 5,
                List.of(new NavegacaoService.Item("www.uol.com.br", 300, 0, 120), new NavegacaoService.Item("a&b<c>.com", 2, 2, 1)),
                List.of(new NavegacaoService.Item("News and Media", 500, 0, 200), new NavegacaoService.Item(null, 3, 0, 0)),
                List.of(new NavegacaoService.ItemIp(q, 1200, 45, 600)), "Últimos 7 dias");
        List<NavegacaoService.Acesso> bloqueios = List.of(new NavegacaoService.Acesso(LocalDateTime.of(2026, 11, 27, 10, 15),
                "www.jogos.com", "https://www.jogos.com/", "Games", true, null, q));
        CabecalhoRelatorioService.Cabecalho cab = new CabecalhoRelatorioService.Cabecalho("Prefeitura de Teste", "TI", null, null, null);

        byte[] pdf = Pdf.gerar(RelatorioNavegacaoHtml.montar(new RelatorioNavegacaoHtml.Dados(cab, "Analista \"da\" TI",
                LocalDateTime.of(2026, 11, 29, 9, 0), List.of("Pessoa: Eduardo (emauricio)"), r, bloqueios)));

        String t;
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            t = new PDFTextStripper().getText(doc);
        }
        assertTrue(t.contains("Prefeitura de Teste"));
        assertTrue(t.contains("Relatório de Navegação na Internet"));
        assertTrue(t.contains("Últimos 7 dias"));
        assertTrue(t.contains("Pessoa: Eduardo (emauricio)"));
        assertTrue(t.contains("a&b<c>.com"));
        assertTrue(t.contains("(sem categoria)"));
        assertTrue(t.contains("PC-SAUDE-01"));
        assertTrue(t.contains("www.jogos.com"));
        assertTrue(t.contains("DOCUMENTO RESTRITO"));
        assertTrue(t.contains("10h00"), "600 minutos de navegação");
    }

}
