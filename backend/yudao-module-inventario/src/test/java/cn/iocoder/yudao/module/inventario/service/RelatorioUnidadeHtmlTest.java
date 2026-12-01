package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RelatorioUnidadeHtmlTest {

    private static AtivoVOs.Resp ativo(long id, String nome, String tipo) {
        AtivoVOs.Resp a = new AtivoVOs.Resp();
        a.setId(id);
        a.setNome(nome);
        a.setTipo(tipo);
        a.setSituacao("em_uso");
        a.setOrigem("ocs");
        return a;
    }

    @Test
    void pdfTemResumoListasRedeSemCadastroEAssinaturas() throws Exception {
        AtivoVOs.Resp pc = ativo(1, "UBS-VX-01", "desktop");
        pc.setPatrimonio("30111");
        pc.setUsuarioNome("Maria & José <recepção>");
        pc.setSoNome("Windows 10 Pro");
        pc.setSoSemSuporte(true);
        pc.setSemContato(true);
        pc.setMemoriaMb(8192);
        pc.setDiscoTotalMb(256_000L);
        pc.setDiscoTipo("ssd");
        AtivoVOs.Resp imp = ativo(2, "IMP-VX", "impressora");
        imp.setPaginas(48213L);
        AtivoVOs.Resp tel = ativo(3, "Avaya 172.21.9.100", "telefone");
        tel.setFabricante("Avaya");
        tel.setMac("C8:1F:EA:B9:11:DD");

        String html = RelatorioUnidadeHtml.montar(new RelatorioUnidadeHtml.Dados(
                new RelatorioUnidadeHtml.Cabecalho("Prefeitura de Teste", "Gerência de TI", null, null),
                "UBS Vila Xavier", List.of("inclui as 2 unidades abaixo dela"), "Administrador", LocalDateTime.of(2026, 12, 1, 9, 30),
                List.of(pc, imp, tel), Map.of(2L, 7),
                List.of(new RelatorioUnidadeHtml.Desconhecido("172.21.9.21", "A4:D7:3C:72:56:6D", null, "-", LocalDateTime.now())), 1));
        byte[] pdf = Pdf.gerar(html);

        String texto;
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            texto = new PDFTextStripper().getText(doc).replaceAll("\\s+", " ");
        }
        assertTrue(texto.contains("Prefeitura de Teste"), "cabeçalho do órgão");
        assertTrue(texto.contains("Relatório de equipamentos"));
        assertTrue(texto.contains("UBS Vila Xavier"));
        assertTrue(texto.contains("Computadores e notebooks (1)"));
        assertTrue(texto.contains("Impressoras (1)"));
        assertTrue(texto.contains("Telefones (1)"));
        assertTrue(texto.contains("Maria & José <recepção>"), "texto de fora sai escapado e legível");
        assertTrue(texto.contains("sem comunicação; sistema sem suporte"));
        assertTrue(texto.contains("7%"), "toner mais baixo");
        assertTrue(texto.contains("172.21.9.21"), "rede sem cadastro");
        assertTrue(texto.contains("Conferido por"));
        assertFalse(texto.contains("Servidores"), "grupo vazio não aparece");
    }

    @Test
    void ipEmOrdemNumerica() {
        assertTrue(RelatorioInventarioService.ipOrdenavel("10.0.0.9").compareTo(RelatorioInventarioService.ipOrdenavel("10.0.0.10")) < 0);
    }

}
