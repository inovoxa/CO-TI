package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.FIRMWARE;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.MODELO;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.NUMERO;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.SERIE;
import static org.junit.jupiter.api.Assertions.*;

class OidTelefoneTest {

    @Test
    void numeroSaiDoEnderecoSip() {
        assertEquals("2031", OidTelefone.extrair(NUMERO, "sip:2031@10.0.0.5"));
        assertEquals("2031", OidTelefone.extrair(NUMERO, "<sip:2031@pabx.local>"));
        assertEquals("2031", OidTelefone.extrair(NUMERO, " 2031 "));
        // o número completo, como o aparelho informa
        assertEquals("+551633012031", OidTelefone.extrair(NUMERO, "tel:+551633012031"));
        assertEquals("+551633012031", OidTelefone.extrair(NUMERO, "<sip:+551633012031@pabx.local>"));
        assertEquals("(16) 3301-2031", OidTelefone.extrair(NUMERO, "(16) 3301-2031"));
        // formatado não cabe em 20: só os dígitos
        assertEquals("+550169330120319", OidTelefone.extrair(NUMERO, "+55 (016) 93301-20319"));
        // texto, zero e um dígito só não são ramal
        assertNull(OidTelefone.extrair(NUMERO, "Recepção"));
        assertNull(OidTelefone.extrair(NUMERO, "0000"));
        assertNull(OidTelefone.extrair(NUMERO, "7"));
        assertNull(OidTelefone.extrair(NUMERO, ""));
    }

    @Test
    void numeroCompletoBateComORamal() {
        assertTrue(OidTelefone.bate(NUMERO, "+55 16 3301-2031", "2031"));
        assertTrue(OidTelefone.bate(NUMERO, "(16) 3301-2031", "1633012031"));
        // número curto que só termina igual não é o mesmo ramal
        assertFalse(OidTelefone.bate(NUMERO, "12031", "2031"));
        // o ramal do aparelho não vale pelo número completo digitado
        assertFalse(OidTelefone.bate(NUMERO, "2031", "1633012031"));
    }

    @Test
    void prefereONumeroCompletoAoRamal() {
        Map<String, String> arvore = new LinkedHashMap<>();
        arvore.put("1.3.6.1.4.1.3990.9.1.1.0", "2031");
        arvore.put("1.3.6.1.4.1.3990.9.1.7.0", "+55 16 3301-2031");
        assertEquals(List.of("1.3.6.1.4.1.3990.9.1.7.0", "1.3.6.1.4.1.3990.9.1.1.0"),
                OidTelefone.candidatos(NUMERO, arvore, "2031"));
    }

    @Test
    void seriePodeSerTexto() {
        assertEquals("13A9F00123", OidTelefone.extrair(SERIE, "13A9F00123"));
        assertTrue(OidTelefone.bate(SERIE, "13a9f00123", "13A9F00123"));
        assertFalse(OidTelefone.bate(SERIE, "13A9F00124", "13A9F00123"));
    }

    @Test
    void acharOOidQueDevolveORamal() {
        Map<String, String> arvore = new LinkedHashMap<>();
        arvore.put("1.3.6.1.4.1.6889.2.69.5.1.10.0", "96x1 H.323");
        arvore.put("1.3.6.1.4.1.6889.2.69.5.1.92.0", "2031");
        arvore.put("1.3.6.1.4.1.6889.2.69.5.1.9.0", "sip:2031@10.0.0.5");
        arvore.put("1.3.6.1.4.1.6889.2.69.5.1.200.0", "12031"); // contém, mas não é
        // na ordem da árvore (9 antes de 92), não na ordem do texto
        assertEquals(List.of("1.3.6.1.4.1.6889.2.69.5.1.9.0", "1.3.6.1.4.1.6889.2.69.5.1.92.0"),
                OidTelefone.candidatos(NUMERO, arvore, "2031"));
        // ramal curto demais bate com qualquer contador: não aprende
        assertEquals(List.of(), OidTelefone.candidatos(NUMERO, Map.of("1.3.6.1.4.1.1.0", "20"), "20"));
    }

    @Test
    void juntarFicaComOQueBateuNosDois() {
        List<String> a = List.of("1.3.6.1.4.1.1.1", "1.3.6.1.4.1.1.2");
        assertEquals(List.of("1.3.6.1.4.1.1.2"), OidTelefone.juntar(a, List.of("1.3.6.1.4.1.1.2", "1.3.6.1.4.1.1.9")));
        // nada em comum: recomeça pelo aparelho novo
        assertEquals(List.of("1.3.6.1.4.1.1.9"), OidTelefone.juntar(a, List.of("1.3.6.1.4.1.1.9")));
        assertEquals(List.of("1.3.6.1.4.1.1.9"), OidTelefone.juntar(List.of(), List.of("1.3.6.1.4.1.1.9")));
    }

    @Test
    void candidatosGuardadosVoltamIguais() {
        List<String> l = List.of("1.3.6.1.4.1.1.1", "1.3.6.1.4.1.1.2");
        assertEquals(l, OidTelefone.lerCandidatos(OidTelefone.guardarCandidatos(l)));
        assertEquals(List.of(), OidTelefone.lerCandidatos("lixo\n"));
    }

    @Test
    void gatewayEModelo() {
        assertEquals("10.0.12.1", OidTelefone.gateway("10.0.12.1"));
        assertNull(OidTelefone.gateway("0.0.0.0"));
        assertNull(OidTelefone.gateway("300.1.1.1"));
        assertNull(OidTelefone.gateway("fe80::1"));
        assertEquals("yealink t31p", OidTelefone.chaveModelo("  Yealink   T31P "));
        assertNull(OidTelefone.chaveModelo(" "));
        assertTrue(OidTelefone.oidValido("1.3.6.1.4.1.6889.2.69.5.1.92.0"));
        assertFalse(OidTelefone.oidValido("1.3.6.1.4.1.x"));
        assertFalse(OidTelefone.oidValido("2.5.4"));
    }

    @Test
    void modeloEFirmwareBatemSemEspacoNemV() {
        assertTrue(OidTelefone.bate(MODELO, "9608G", "9608 g"));
        assertFalse(OidTelefone.bate(MODELO, "9611G", "9608G"));
        assertTrue(OidTelefone.bate(FIRMWARE, "6.8.5.04", "v6.8.5.04"));
        assertFalse(OidTelefone.bate(FIRMWARE, "6.8.5.04", "6.8.5"));
        Map<String, String> arvore = new LinkedHashMap<>();
        arvore.put("1.3.6.1.4.1.6889.2.69.6.1.4.0", "Avaya Phone");
        arvore.put("1.3.6.1.4.1.6889.2.69.6.1.5.0", "J139");
        arvore.put("1.3.6.1.4.1.6889.2.69.6.1.6.0", "4.0.13.0.6");
        assertEquals(List.of("1.3.6.1.4.1.6889.2.69.6.1.5.0"), OidTelefone.candidatos(MODELO, arvore, "j139"));
        assertEquals(List.of("1.3.6.1.4.1.6889.2.69.6.1.6.0"), OidTelefone.candidatos(FIRMWARE, arvore, "4.0.13.0.6"));
    }

    @Test
    void modeloMaisPrecisoQueODoAparelhoFica() {
        // digitado antes de o aparelho responder, ou já lido pelo OID: fica o exato
        assertEquals("9608G", OidTelefone.modeloMaisPreciso("9608G", null, "Avaya Phone"));
        assertEquals("9608G", OidTelefone.modeloMaisPreciso("9608G", "Avaya Phone", "avaya  phone"));
        // o mesmo que o aparelho diz, ou nada guardado: vale o do aparelho
        assertNull(OidTelefone.modeloMaisPreciso("Avaya Phone", "Avaya Phone", "Avaya Phone"));
        assertNull(OidTelefone.modeloMaisPreciso(null, null, "Avaya Phone"));
        // outro aparelho no mesmo IP (o que ele informa mudou): o guardado era do anterior
        assertNull(OidTelefone.modeloMaisPreciso("9608G", "Avaya Phone", "Yealink T31P"));
    }

}
