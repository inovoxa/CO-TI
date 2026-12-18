package cn.iocoder.yudao.module.itsm.dominio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmailLayoutTest {

    @Test
    void botaoTabelaECitacaoGanhamEstiloNaPropriaTag() {
        String h = EmailLayout.estilizar("<p><a class=\"botao\" href=\"https://x/1\">Abrir</a></p>"
                + "<table class=\"dados\"><tr><td>Prioridade</td><td>Alta</td></tr></table><blockquote>texto</blockquote>"
                + "<p class=\"aviso\">atenção</p>");
        assertTrue(h.contains("href=\"https://x/1\""));
        assertTrue(h.contains("background:" + EmailLayout.COR_BOTAO + ";color:#ffffff"));
        assertTrue(h.contains("width:38%"));
        assertTrue(h.contains("<blockquote style="));
        assertTrue(h.contains("#fff7e6"));
        assertFalse(h.contains("class="), "as classes de marcação saem depois de virar estilo");
    }

    @Test
    void molduraTemOrgaoEscapadoMarcaDeRespostaEAssinatura() {
        String h = EmailLayout.montar("Prefeitura <Teste>", "<p>oi</p>", "<b>Equipe de TI</b>", "Rodapé & aviso", Email.MARCA_RESPOSTA);
        assertTrue(h.startsWith("<!DOCTYPE html>"));
        assertTrue(h.contains("Prefeitura &lt;Teste&gt;"));
        assertTrue(h.contains(Email.MARCA_RESPOSTA), "o coletor corta a resposta pela marca");
        assertTrue(h.indexOf(Email.MARCA_RESPOSTA) < h.indexOf("<p>oi</p>"));
        assertTrue(h.contains("<b>Equipe de TI</b>"));
        assertTrue(h.contains("Rodapé &amp; aviso"));
        assertEquals("", Email.semCitacao(h).replaceAll("(?s).*<body[^>]*>", "").replaceAll("<[^>]+>", "").trim(),
                "o que vem antes da marca é só a moldura, sem texto");
    }

    @Test
    void semOrgaoUsaCti() {
        assertTrue(EmailLayout.montar(null, "", null, null, null).contains(">CTI</span>"));
    }
}
