package cn.iocoder.yudao.module.itsm.ad;

import cn.iocoder.yudao.module.itsm.config.ItsmProperties;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ExecutorAdSshTest {

    private static final String SCRIPT = "C:\\Scripts\\Executar_AD_Automatico.ps1";

    @Test
    void dadosDoFormularioNuncaEntramCruNoComando() {
        String perigoso = "{\"nome_completo\":\"Ana\\\"; Remove-Item C:\\\\ -Recurse; \\\"\"}";
        String cmd = ExecutorAdSsh.comando(SCRIPT, "Criar", perigoso);
        assertFalse(cmd.contains("Remove-Item"), "o JSON vai em Base64");
        String b64 = cmd.substring(cmd.lastIndexOf(' ') + 1);
        assertEquals(perigoso, new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8));
        assertTrue(cmd.startsWith("powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File \"" + SCRIPT + "\" -Acao Criar"));
    }

    @Test
    void acaoEScriptSoDeListaFechada() {
        assertThrows(IllegalArgumentException.class, () -> ExecutorAdSsh.comando(SCRIPT, "Criar; whoami", "{}"));
        assertThrows(IllegalArgumentException.class, () -> ExecutorAdSsh.comando("C:\\x.ps1\"; whoami", "Reset", "{}"));
        assertThrows(IllegalArgumentException.class, () -> ExecutorAdSsh.comando("/tmp/x.ps1", "Reset", "{}"));
    }

    @Test
    void semImpressaoDigitalNaoConfigura() {
        ItsmProperties.Ssh s = new ItsmProperties.Ssh();
        s.setHost("dc01");
        assertThrows(IllegalStateException.class, () -> new ExecutorAdSsh(s));
    }

    @Test
    void chaveGeradaSaiNoFormatoDoAuthorizedKeysEVoltaAoLer() throws Exception {
        ExecutorAdSsh.ParDeChaves par = ExecutorAdSsh.gerarChave("co-ti");
        assertTrue(par.privadaPem().startsWith("-----BEGIN PRIVATE KEY-----\n"));
        assertTrue(par.publicaOpenSsh().matches("^ecdsa-sha2-nistp256 [A-Za-z0-9+/=]+ co-ti$"), par.publicaOpenSsh());
        // a privada guardada, com a pública ao lado, vira o mesmo par
        assertEquals(par.publicaOpenSsh(), ExecutorAdSsh.publicaDe(par.privadaPem(), par.publicaOpenSsh(), "co-ti"));
        ItsmProperties.Ssh s = new ItsmProperties.Ssh();
        s.setChavePrivadaTexto(par.privadaPem());
        s.setChavePublica(par.publicaOpenSsh());
        try (net.schmizz.sshj.SSHClient ssh = new net.schmizz.sshj.SSHClient()) {
            java.security.PrivateKey privada = ExecutorAdSsh.chave(ssh, s).getPrivate();
            java.security.Signature assina = java.security.Signature.getInstance("SHA256withECDSA");
            assina.initSign(privada);
            assina.update(new byte[]{1, 2, 3});
            byte[] assinatura = assina.sign();
            java.security.Signature confere = java.security.Signature.getInstance("SHA256withECDSA");
            confere.initVerify(ExecutorAdSsh.chave(ssh, s).getPublic());
            confere.update(new byte[]{1, 2, 3});
            assertTrue(confere.verify(assinatura));
        }
    }

    @Test
    void textoQueNaoEChaveEhRecusado() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ExecutorAdSsh.publicaDe("isso não é chave", null, null));
        assertTrue(e.getMessage().startsWith("A chave privada não pôde ser lida"));
    }

    @Test
    void impressaoDigitalNoFormatoQueOVerificadorAceita() throws Exception {
        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("EC");
        g.initialize(256);
        java.security.PublicKey k = g.generateKeyPair().getPublic();
        String fp = ExecutorAdSsh.impressao(k);
        assertTrue(fp.startsWith("SHA256:") && !fp.endsWith("="), fp);
        assertTrue(net.schmizz.sshj.transport.verification.FingerprintVerifier.getInstance(fp).verify("dc01", 22, k));
        java.security.PublicKey outra = g.generateKeyPair().getPublic();
        assertFalse(net.schmizz.sshj.transport.verification.FingerprintVerifier.getInstance(fp).verify("dc01", 22, outra));
    }

    @Test
    void diagnosticoVaiCodificadoESemAspasNoComando() {
        String cmd = ExecutorAdSsh.comandoDiagnostico(SCRIPT);
        assertTrue(cmd.startsWith("powershell.exe -NoProfile -NonInteractive -EncodedCommand "));
        String b64 = cmd.substring(cmd.lastIndexOf(' ') + 1);
        String ps = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_16LE);
        assertTrue(ps.contains("$s = '" + SCRIPT + "'"));
        assertTrue(ps.contains("Get-ADDomain"));
        assertFalse(cmd.contains("\""));
        assertThrows(IllegalArgumentException.class, () -> ExecutorAdSsh.comandoDiagnostico("C:\\x'; whoami; '.ps1"));
    }

    @Test
    void pegaOJsonMesmoComAvisosAntes() {
        assertEquals("{\"sucesso\":true}", ExecutorAdSsh.ultimaLinhaJson("AVISO: módulo carregado\r\n{\"sucesso\":true}\r\n"));
        assertNull(ExecutorAdSsh.ultimaLinhaJson("erro qualquer"));
    }

}
