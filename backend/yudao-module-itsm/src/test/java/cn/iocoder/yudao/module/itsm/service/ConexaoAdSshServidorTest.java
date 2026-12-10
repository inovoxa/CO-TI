package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSsh;
import cn.iocoder.yudao.module.itsm.config.ItsmProperties;
import net.schmizz.sshj.SSHClient;
import org.apache.sshd.server.Environment;
import org.apache.sshd.server.ExitCallback;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.channel.ChannelSession;
import org.apache.sshd.server.command.Command;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** A conexão contra um servidor SSH de verdade (MINA), que responde ao diagnóstico como o PowerShell responderia. */
class ConexaoAdSshServidorTest {

    @TempDir
    static Path pasta;

    private static SshServer servidor;
    private static ExecutorAdSsh.ParDeChaves chaveAutorizada;
    private static final AtomicReference<String> ultimoComando = new AtomicReference<>();

    @BeforeAll
    static void subir() throws IOException {
        chaveAutorizada = ExecutorAdSsh.gerarChave("co-ti");
        byte[] autorizada = Base64.getDecoder().decode(chaveAutorizada.publicaOpenSsh().split(" ")[1]);
        servidor = SshServer.setUpDefaultServer();
        servidor.setHost("127.0.0.1");
        servidor.setPort(0);
        SimpleGeneratorHostKeyProvider chaves = new SimpleGeneratorHostKeyProvider(pasta.resolve("host.ser"));
        chaves.setAlgorithm("EC");
        servidor.setKeyPairProvider(chaves);
        servidor.setPublickeyAuthenticator((usuario, chave, sessao) -> "svc-coti-ad".equals(usuario)
                && java.util.Arrays.equals(blob(chave), autorizada));
        servidor.setPasswordAuthenticator((usuario, senha, sessao) -> "svc-coti-ad".equals(usuario) && "certa".equals(senha));
        servidor.setCommandFactory((canal, comando) -> new Responde(comando));
        servidor.start();
    }

    @AfterAll
    static void descer() throws IOException {
        servidor.stop(true);
    }

    private static byte[] blob(PublicKey k) {
        return new net.schmizz.sshj.common.Buffer.PlainBuffer().putPublicKey(k).getCompactData();
    }

    private static ItsmProperties.Ssh cfg(String impressao) {
        ItsmProperties.Ssh s = new ItsmProperties.Ssh();
        s.setHost("127.0.0.1");
        s.setPorta(servidor.getPort());
        s.setUsuario("svc-coti-ad");
        s.setImpressaoDigital(impressao);
        s.setTempoLimiteSeg(20);
        return s;
    }

    @Test
    void impressaoBuscadaAbreAChaveGeradaEntraEODiagnosticoVolta() throws Exception {
        ExecutorAdSsh.ChaveDoServidor apresentada = ExecutorAdSsh.chaveDoServidor("127.0.0.1", servidor.getPort());
        assertTrue(apresentada.impressao().startsWith("SHA256:"));
        ItsmProperties.Ssh s = cfg(apresentada.impressao());
        s.setChavePrivadaTexto(chaveAutorizada.privadaPem());
        s.setChavePublica(chaveAutorizada.publicaOpenSsh());
        try (SSHClient ssh = ExecutorAdSsh.abrir(s)) {
            ExecutorAdSsh.entrar(ssh, s);
            Map<String, Object> r = ExecutorAdSsh.diagnosticar(ssh, s);
            assertEquals(true, r.get("script"));
            assertEquals("pma.local", r.get("dominioAd"));
        }
        assertTrue(ultimoComando.get().startsWith("powershell.exe -NoProfile -NonInteractive -EncodedCommand "));
    }

    @Test
    void executarDevolveOJsonDoScript() throws Exception {
        ItsmProperties.Ssh s = cfg(ExecutorAdSsh.chaveDoServidor("127.0.0.1", servidor.getPort()).impressao());
        s.setSenha("certa");
        assertEquals("{\"sucesso\":true,\"acao_real\":\"Reset\"}", new ExecutorAdSsh(s).executar("Reset", "{\"login\":\"ana\"}"));
        assertTrue(ultimoComando.get().contains("-Acao Reset -DadosB64 "));
    }

    @Test
    void impressaoErradaNaoConectaEExplica() {
        ItsmProperties.Ssh s = cfg("SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
        s.setSenha("certa");
        Exception e = assertThrows(Exception.class, () -> ExecutorAdSsh.abrir(s).close());
        assertTrue(ConexaoAdSshService.explicar(e, "127.0.0.1", s.getPorta(), "svc-coti-ad").startsWith("A impressão digital do servidor não confere"),
                ConexaoAdSshService.explicar(e, "127.0.0.1", s.getPorta(), "svc-coti-ad"));
    }

    @Test
    void chaveNaoAutorizadaOuSenhaErradaEhRecusadaEExplica() throws Exception {
        String fp = ExecutorAdSsh.chaveDoServidor("127.0.0.1", servidor.getPort()).impressao();
        ItsmProperties.Ssh comSenha = cfg(fp);
        comSenha.setSenha("errada");
        ItsmProperties.Ssh comOutraChave = cfg(fp);
        ExecutorAdSsh.ParDeChaves outra = ExecutorAdSsh.gerarChave("x");
        comOutraChave.setChavePrivadaTexto(outra.privadaPem());
        comOutraChave.setChavePublica(outra.publicaOpenSsh());
        for (ItsmProperties.Ssh s : new ItsmProperties.Ssh[]{comSenha, comOutraChave}) {
            SSHClient ssh = ExecutorAdSsh.abrir(s);
            Exception e = assertThrows(Exception.class, () -> ExecutorAdSsh.entrar(ssh, s));
            assertTrue(ConexaoAdSshService.explicar(e, "127.0.0.1", s.getPorta(), "svc-coti-ad").startsWith("O servidor recusou a conta svc-coti-ad"));
        }
    }

    @Test
    void portaFechadaExplica() throws Exception {
        int livre;
        try (java.net.ServerSocket ss = new java.net.ServerSocket(0)) {
            livre = ss.getLocalPort();
        }
        Exception e = assertThrows(Exception.class, () -> ExecutorAdSsh.chaveDoServidor("127.0.0.1", livre));
        assertTrue(ConexaoAdSshService.explicar(e, "127.0.0.1", livre, null).startsWith("Nada atendeu em 127.0.0.1:" + livre), e.toString());
    }

    /** Faz o papel do PowerShell: o diagnóstico e o script respondem uma linha JSON. */
    private static final class Responde implements Command {
        private final String comando;
        private OutputStream saida;
        private ExitCallback fim;

        Responde(String comando) {
            this.comando = comando;
        }

        @Override
        public void start(ChannelSession canal, Environment env) throws IOException {
            ultimoComando.set(comando);
            String json = comando.contains("-EncodedCommand")
                    ? "{\"usuario\":\"pma\\\\svc-coti-ad\",\"computador\":\"DC01\",\"script\":true,\"config\":true,\"configErro\":null,"
                    + "\"dominio\":\"pma.local\",\"moduloAd\":true,\"dominioAd\":\"pma.local\",\"adErro\":null}"
                    : "{\"sucesso\":true,\"acao_real\":\"Reset\"}";
            saida.write(("AVISO: algo do PowerShell\r\n" + json + "\r\n").getBytes(StandardCharsets.UTF_8));
            saida.flush();
            fim.onExit(0);
        }

        @Override
        public void destroy(ChannelSession canal) {
        }

        @Override
        public void setInputStream(InputStream in) {
        }

        @Override
        public void setOutputStream(OutputStream out) {
            this.saida = out;
        }

        @Override
        public void setErrorStream(OutputStream err) {
        }

        @Override
        public void setExitCallback(ExitCallback callback) {
            this.fim = callback;
        }
    }

}
