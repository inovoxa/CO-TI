package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.module.inventario.dominio.SoftwareDesatualizado.*;
import static org.junit.jupiter.api.Assertions.*;

/** Nomes reais do catálogo do OCS: o padrão precisa pegar o software certo e só ele. */
class SoftwareDesatualizadoTest {

    private static Regra regra(String tipo, String padrao, String excluir, String minima, int tolerancia) {
        return Regra.de(1L, tipo, padrao, excluir, minima, tolerancia);
    }

    @Test
    void padraoCasaPelasPalavras() {
        Regra office = regra(SEM_SUPORTE, "microsoft office 2016", "visual studio runtime", null, 0);
        assertTrue(office.casa("Microsoft Office Professional Plus 2016"));
        assertTrue(office.casa("Microsoft Office Home and Business 2016 - pt-br"));
        assertFalse(office.casa("Microsoft Office Professional Plus 2019"));
        assertFalse(office.casa("Microsoft 365 Apps for business - pt-br"));
        assertFalse(office.casa("Microsoft Visual Studio 2010 Tools for Office Runtime (x64) 2016"), "excluir descarta");

        Regra java7 = regra(SEM_SUPORTE, "java 7 update", null, null, 0);
        assertTrue(java7.casa("Java 7 Update 80"));
        assertTrue(java7.casa("Java(TM) 7 Update 45 (64-bit)"));
        assertFalse(java7.casa("Java 8 Update 71"), "71 não é 7");

        Regra edge = regra(RECENTE, "microsoft edge", "update", null, 2);
        assertTrue(edge.casa("Microsoft Edge"));
        assertFalse(edge.casa("Microsoft Edge Update"));

        assertTrue(regra(RECENTE, "7 zip", null, null, 1).casa("7-Zip 24.08 (x64)"));
        assertTrue(regra(RECENTE, "adobe reader", null, null, 1).casa("Adobe Acrobat Reader DC - Português"));
        assertTrue(regra(RECENTE, "adobe reader", null, null, 1).casa("Adobe Reader XI (11.0.23) - Português"));
    }

    @Test
    void versaoNoPadraoCasaComOPrefixo() {
        Regra py = regra(SEM_SUPORTE, "python 2.7", null, null, 0);
        assertTrue(py.casa("Python 2.7.18 (64-bit)"));
        assertTrue(py.casa("Python 2.7"));
        assertFalse(py.casa("Python 3.7.2 (64-bit)"));
        assertFalse(py.casa("Python 3.12.7"));
    }

    @Test
    void acentoECaixaNaoImportam() {
        assertTrue(regra(SEM_SUPORTE, "SISTEMA DE PONTO", null, null, 0).casa("Sistema de Ponto Eletrônico"));
        assertTrue(regra(SEM_SUPORTE, "eletronico", null, null, 0).casa("Sistema de Ponto Eletrônico"));
    }

    @Test
    void versaoMinima() {
        Regra r = regra(MINIMA, "7 zip", null, "24.08", 0);
        assertEquals(DESATUALIZADO, situacao(r, "23.01", null));
        assertEquals(DESATUALIZADO, situacao(r, "24.07", null));
        assertNull(situacao(r, "24.08", null));
        assertNull(situacao(r, "24.8", null), "24.08 e 24.8 são a mesma versão");
        assertNull(situacao(r, "24.09.1", null));
        assertNull(situacao(r, "", null), "sem versão não acusa");
        assertNull(situacao(r, "desconhecida", null));
    }

    @Test
    void maisRecenteDoParqueComTolerancia() {
        Regra chrome = regra(RECENTE, "google chrome", null, null, 2);
        String recente = maior(Arrays.asList("131.0.6778.86", "128.0.1", null, "", "beta", "120.0.6099.71"));
        assertEquals("131.0.6778.86", recente);
        assertNull(situacao(chrome, "129.0.1", recente), "2 versões atrás ainda vale");
        assertEquals(DESATUALIZADO, situacao(chrome, "128.0.1", recente));
        assertEquals(DESATUALIZADO, situacao(chrome, "120.0.6099.71", recente));
        assertNull(situacao(chrome, "131.0.1", null), "sem referência não acusa");
    }

    @Test
    void excluirTambemValeParaAVersao() {
        Regra firefox = regra(RECENTE, "mozilla firefox", "esr", null, 2);
        assertTrue(firefox.casa("Mozilla Firefox"));
        assertNull(situacao(firefox, "128.3 ESR", "150.0.2"), "ESR segue outro ritmo de versões");
        assertEquals(DESATUALIZADO, situacao(firefox, "131.0", "150.0.2"));
    }

    @Test
    void suspeitoAcusaQualquerVersaoEPegaOsNomesReais() {
        Regra kms = regra(SUSPEITO, "kmspico", null, null, 0);
        assertTrue(kms.casa("KMSpico 10.2.0"));
        assertEquals(SUSPEITO, situacao(kms, "10.2.0", null));
        assertEquals(SUSPEITO, situacao(kms, "", null));
        Regra anydesk = regra(SUSPEITO, "anydesk", null, null, 0);
        assertTrue(anydesk.casa("AnyDesk"));
        assertFalse(anydesk.casa("Aspia Host"));
        assertTrue(regra(SUSPEITO, "wave browser", null, null, 0).casa("Wave Browser"));
        assertFalse(regra(SUSPEITO, "wave browser", null, null, 0).casa("Microsoft Wave Studio"));
        assertNull(erro("KMSpico", SUSPEITO, "kmspico", null, null));
    }

    @Test
    void semSuporteAcusaQualquerVersao() {
        assertEquals(SEM_SUPORTE, situacao(regra(SEM_SUPORTE, "flash player", null, null, 0), "", null));
    }

    @Test
    void comparaNumeroANumero() {
        assertTrue(comparar(numeros("10.0"), numeros("9.9.9")) > 0);
        assertEquals(0, comparar(numeros("8"), numeros("8.0.0")));
        assertArrayEquals(new int[]{131, 0, 6778, 86}, numeros("131.0.6778.86"));
        assertArrayEquals(new int[]{2, 7}, numeros("v2.7 (build x)"));
        assertNull(numeros("abc"));
    }

    @Test
    void erros() {
        assertNotNull(erro("", RECENTE, "chrome", null, 2));
        assertNotNull(erro("Chrome", "outro", "chrome", null, 2));
        assertNotNull(erro("Chrome", RECENTE, " - ", null, 2), "padrão sem palavras");
        assertNotNull(erro("7-Zip", MINIMA, "7 zip", "nova", 0));
        assertNotNull(erro("Chrome", RECENTE, "chrome", null, 21));
        assertNull(erro("7-Zip", MINIMA, "7 zip", "24.08", 0));
        assertNull(erro("Flash", SEM_SUPORTE, "flash player", null, null));
        assertEquals(List.of("python", "2.7.18", "64", "bit"), palavras("Python 2.7.18 (64-bit)"));
    }

}
