package cn.iocoder.yudao.module.itsm.dominio;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** O termo assinado vale pelo texto exato: o hash precisa mudar com qualquer mudança e um nome não pode inventar campos. */
class TermoTest {

    private static Termo.Dados dados(String pessoa, String texto) {
        return new Termo.Dados(15, pessoa, "maria.silva", "UPA Central", texto, "Celular", "Samsung A15 128 GB",
                "356789012345678", "16 99999-0000", null, 42L, LocalDateTime.of(2026, 12, 3, 14, 22), "João Técnico");
    }

    @Test
    void documentoTemOsDadosDoItemEDaPessoa() {
        String d = Termo.documento(dados("Maria Silva", null));
        assertTrue(d.startsWith("TERMO DE RESPONSABILIDADE DE EQUIPAMENTO\nTermo nº 15\n"));
        assertTrue(d.contains("Servidor(a): Maria Silva (maria.silva)\n"));
        assertTrue(d.contains("Setor/Unidade: UPA Central\n"));
        assertTrue(d.contains(Termo.TEXTO_PADRAO));
        assertTrue(d.contains("IMEI, ICCID ou número de série: 356789012345678\n"));
        assertTrue(d.contains("Chamado: #42\n"));
        assertTrue(d.contains("Entregue em 03/12/2026 às 14:22 por João Técnico."));
        assertFalse(d.contains("Patrimônio:"), "campo vazio fica de fora");
    }

    @Test
    void textoDoOrgaoSubstituiOPadrao() {
        String d = Termo.documento(dados("Maria Silva", "  Conforme o Decreto 123, declaro...  "));
        assertTrue(d.contains("\nConforme o Decreto 123, declaro...\n"));
        assertFalse(d.contains(Termo.TEXTO_PADRAO));
    }

    @Test
    void quebraDeLinhaNoNomeNaoCriaCampo() {
        String d = Termo.documento(dados("Maria\nPatrimônio: 999", null));
        assertTrue(d.contains("Servidor(a): Maria Patrimônio: 999 (maria.silva)\n"));
        assertFalse(d.contains("\nPatrimônio: 999"));
    }

    @Test
    void hashMudaComQualquerAlteracao() {
        String d = Termo.documento(dados("Maria Silva", null));
        String h = Termo.hash(d);
        assertEquals(64, h.length());
        assertTrue(Termo.integro(d, h));
        assertTrue(Termo.integro(d, h.toUpperCase()));
        assertFalse(Termo.integro(d.replace("Samsung", "Samsunq"), h));
        assertFalse(Termo.integro(d, null));
    }

    @Test
    void carimboTemPessoaDataIpECodigo() {
        String c = Termo.carimbo("Maria Silva", "maria.silva", LocalDateTime.of(2026, 12, 4, 9, 5, 7), "10.0.15.23", "abc123");
        assertEquals("Assinado eletronicamente por Maria Silva (maria.silva) em 04/12/2026 09:05:07, a partir do IP 10.0.15.23, "
                + "com o próprio login no CO-TI.\nCódigo de verificação (SHA-256 do documento): abc123", c);
    }

    @Test
    void textoLongoDemaisERecusado() {
        assertNull(Termo.erroDoTexto(null));
        assertNull(Termo.erroDoTexto("Declaro..."));
        assertNotNull(Termo.erroDoTexto("x".repeat(Termo.TEXTO_MAXIMO + 1)));
    }

}
