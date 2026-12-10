package cn.iocoder.yudao.module.itsm.ad;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.itsm.config.ItsmProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.common.Buffer;
import net.schmizz.sshj.common.KeyType;
import net.schmizz.sshj.connection.channel.direct.Session;
import net.schmizz.sshj.transport.verification.FingerprintVerifier;
import net.schmizz.sshj.transport.verification.HostKeyVerifier;
import net.schmizz.sshj.userauth.keyprovider.KeyProvider;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Roda o script PowerShell no servidor Windows por SSH (o mesmo protocolo do WF14 do n8n).
 *
 * <p>Segurança:
 * <ul>
 *   <li>a impressão digital da chave do servidor é obrigatória (sem ela, nada conecta: evita homem do meio);</li>
 *   <li>a ação vem de uma lista fechada e os dados vão em Base64 (-DadosB64), então nada digitado no
 *       formulário vira parte do comando;</li>
 *   <li>autenticação por chave privada (preferida) ou senha, ambas fora do código.</li>
 * </ul>
 */
@Slf4j
public class ExecutorAdSsh implements ExecutorAd {

    static final Set<String> ACOES = Set.of("Criar", "Reset", "Reativar", "Desativar", "AcessoPasta", "Transferir", "CriarEmail");
    private static final String PEM_PKCS8 = "-----BEGIN PRIVATE KEY-----";

    /** Par de chaves gerado pelo CO-TI: a privada em PKCS#8 (PEM) e a pública na linha do authorized_keys. */
    public record ParDeChaves(String privadaPem, String publicaOpenSsh) {
    }

    /** Chave que o servidor apresentou ao conectar. */
    public record ChaveDoServidor(String algoritmo, String impressao) {
    }

    private final ItsmProperties.Ssh cfg;

    public ExecutorAdSsh(ItsmProperties.Ssh cfg) {
        validar(cfg);
        this.cfg = cfg;
    }

    /** O que falta para conectar; a mensagem vai para a tela e para o log. */
    public static void validar(ItsmProperties.Ssh cfg) {
        if (cfg.getHost() == null || cfg.getHost().isBlank()) {
            throw new IllegalStateException("Informe o servidor (host) do AD");
        }
        if (cfg.getUsuario() == null || cfg.getUsuario().isBlank()) {
            throw new IllegalStateException("Informe o usuário da conta de serviço");
        }
        if (cfg.getImpressaoDigital() == null || cfg.getImpressaoDigital().isBlank()) {
            throw new IllegalStateException("A impressão digital do servidor é obrigatória (ex.: SHA256:...). "
                    + "Use \"Buscar impressão digital\" ou: ssh-keyscan -t ed25519 servidor | ssh-keygen -lf -");
        }
        if (!temChave(cfg) && (cfg.getSenha() == null || cfg.getSenha().isEmpty())) {
            throw new IllegalStateException("Informe a chave privada ou a senha da conta de serviço");
        }
        validarScript(cfg.getScript());
    }

    @Override
    public String executar(String acao, String dadosJson) throws Exception {
        String comando = comando(cfg.getScript(), acao, dadosJson);
        try (SSHClient ssh = conectar(cfg)) {
            String texto = rodar(ssh, comando, cfg.getTempoLimiteSeg());
            // o script escreve só o JSON; pega a última linha que parece JSON (ignora avisos do PowerShell)
            String json = ultimaLinhaJson(texto);
            if (json == null) {
                throw new IOException("O script não devolveu JSON");
            }
            return json;
        }
    }

    // ------------------------------------------------------------------ conexão

    /** Conecta, confere a impressão digital do servidor e entra com a conta de serviço. */
    public static SSHClient conectar(ItsmProperties.Ssh cfg) throws IOException {
        SSHClient ssh = abrir(cfg);
        entrar(ssh, cfg);
        return ssh;
    }

    /** Só a conexão e a conferência da impressão digital, ainda sem usuário. */
    public static SSHClient abrir(ItsmProperties.Ssh cfg) throws IOException {
        SSHClient ssh = new SSHClient();
        try {
            ssh.addHostKeyVerifier(FingerprintVerifier.getInstance(cfg.getImpressaoDigital().trim()));
            ssh.setConnectTimeout((int) TimeUnit.SECONDS.toMillis(15));
            ssh.setTimeout((int) TimeUnit.SECONDS.toMillis(cfg.getTempoLimiteSeg()));
            ssh.connect(cfg.getHost().trim(), cfg.getPorta());
            return ssh;
        } catch (IOException | RuntimeException e) {
            fechar(ssh);
            throw e;
        }
    }

    /** Entra com a conta de serviço numa conexão já aberta. */
    public static void entrar(SSHClient ssh, ItsmProperties.Ssh cfg) throws IOException {
        try {
            if (temChave(cfg)) {
                ssh.authPublickey(cfg.getUsuario().trim(), chave(ssh, cfg));
            } else {
                ssh.authPassword(cfg.getUsuario().trim(), cfg.getSenha());
            }
        } catch (IOException | RuntimeException e) {
            fechar(ssh);
            throw e;
        }
    }

    private static void fechar(SSHClient ssh) {
        try {
            ssh.close();
        } catch (IOException ignorada) {
            // a conexão já caiu
        }
    }

    /** Roda um comando e devolve a saída padrão inteira. */
    static String rodar(SSHClient ssh, String comando, int tempoLimiteSeg) throws IOException {
        try (Session s = ssh.startSession()) {
            Session.Command cmd = s.exec(comando);
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            cmd.getInputStream().transferTo(saida);
            cmd.join(tempoLimiteSeg, TimeUnit.SECONDS);
            return saida.toString(StandardCharsets.UTF_8).trim();
        }
    }

    /**
     * Confere, no servidor já conectado, o que o script precisa: o script e o coti-ad.config.json no lugar, o módulo
     * ActiveDirectory e se a conta enxerga o domínio. Não altera nada no AD.
     */
    public static Map<String, Object> diagnosticar(SSHClient ssh, ItsmProperties.Ssh cfg) throws IOException {
        String json = ultimaLinhaJson(rodar(ssh, comandoDiagnostico(cfg.getScript()), Math.min(cfg.getTempoLimiteSeg(), 60)));
        if (json == null) {
            throw new IOException("O PowerShell do servidor não respondeu ao teste");
        }
        return JsonUtils.parseObject(json, new TypeReference<LinkedHashMap<String, Object>>() {
        });
    }

    /** O PowerShell vai em -EncodedCommand: nenhuma aspa passa pelo cmd.exe do OpenSSH do Windows. */
    static String comandoDiagnostico(String script) {
        validarScript(script);
        String ps = """
                $ErrorActionPreference = 'SilentlyContinue'
                [Console]::OutputEncoding = [Text.Encoding]::UTF8
                $s = '%s'
                $c = Join-Path (Split-Path $s) 'coti-ad.config.json'
                $r = [ordered]@{ usuario = [string](whoami); computador = $env:COMPUTERNAME
                    script = (Test-Path -LiteralPath $s); config = (Test-Path -LiteralPath $c); configErro = $null; dominio = $null
                    moduloAd = [bool](Get-Module -ListAvailable ActiveDirectory); dominioAd = $null; adErro = $null }
                if ($r.config) {
                    try {
                        $j = Get-Content -Raw -Encoding UTF8 -LiteralPath $c | ConvertFrom-Json -ErrorAction Stop
                        $f = @('Dominio', 'DominioNetbios', 'SufixoEmail', 'OuDesativados') | Where-Object { [string]::IsNullOrWhiteSpace($j.$_) }
                        if ($f) { $r.configErro = 'faltam os campos ' + ($f -join ', ') }
                        $r.dominio = [string]$j.Dominio
                    } catch { $r.configErro = 'o arquivo não é um JSON válido' }
                }
                if ($r.moduloAd) {
                    try { Import-Module ActiveDirectory -ErrorAction Stop; $r.dominioAd = [string](Get-ADDomain -ErrorAction Stop).DNSRoot }
                    catch { $r.adErro = $_.Exception.Message }
                }
                $r | ConvertTo-Json -Compress
                """.formatted(script);
        String b64 = Base64.getEncoder().encodeToString(ps.getBytes(StandardCharsets.UTF_16LE));
        return "powershell.exe -NoProfile -NonInteractive -EncodedCommand " + b64;
    }

    /** Conecta só até a troca de chaves, para mostrar a chave que o servidor apresenta. Não entra com usuário nenhum. */
    public static ChaveDoServidor chaveDoServidor(String host, int porta) throws IOException {
        AtomicReference<PublicKey> vista = new AtomicReference<>();
        try (SSHClient ssh = new SSHClient()) {
            ssh.addHostKeyVerifier(new HostKeyVerifier() {
                @Override
                public boolean verify(String h, int p, PublicKey key) {
                    vista.set(key);
                    return true;
                }

                @Override
                public List<String> findExistingAlgorithms(String h, int p) {
                    return List.of();
                }
            });
            ssh.setConnectTimeout((int) TimeUnit.SECONDS.toMillis(15));
            ssh.setTimeout((int) TimeUnit.SECONDS.toMillis(15));
            ssh.connect(host.trim(), porta);
        }
        PublicKey k = vista.get();
        if (k == null) {
            throw new IOException("O servidor não apresentou chave");
        }
        return new ChaveDoServidor(KeyType.fromKey(k).toString(), impressao(k));
    }

    /** Impressão digital no formato do ssh-keygen -lf: SHA256: e o Base64 sem "=". */
    public static String impressao(PublicKey k) {
        try {
            byte[] blob = new Buffer.PlainBuffer().putPublicKey(k).getCompactData();
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(blob);
            return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ chaves

    /** Gera um par ECDSA P-256 (aceito pelo OpenSSH do Windows) para a conta de serviço. */
    public static ParDeChaves gerarChave(String comentario) {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair kp = g.generateKeyPair();
            String pem = PEM_PKCS8 + "\n" + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                    .encodeToString(kp.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n";
            return new ParDeChaves(pem, linhaPublica(kp.getPublic(), comentario));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível gerar a chave", e);
        }
    }

    /** A linha que vai no authorized_keys: "tipo base64 comentário". */
    public static String linhaPublica(PublicKey k, String comentario) {
        String linha = KeyType.fromKey(k) + " " + Base64.getEncoder().encodeToString(new Buffer.PlainBuffer().putPublicKey(k).getCompactData());
        return comentario == null || comentario.isBlank() ? linha : linha + " " + comentario.trim();
    }

    /**
     * A chave pública de uma chave privada em texto (gerada aqui, com a pública junto, ou colada em formato OpenSSH/PEM).
     *
     * @throws IllegalArgumentException se o texto não for uma chave que dê para usar
     */
    public static String publicaDe(String privada, String publicaConhecida, String comentario) {
        try (SSHClient ssh = new SSHClient()) {
            ItsmProperties.Ssh c = new ItsmProperties.Ssh();
            c.setChavePrivadaTexto(privada);
            c.setChavePublica(publicaConhecida);
            return linhaPublica(chave(ssh, c).getPublic(), comentario);
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("A chave privada não pôde ser lida: " + explicarChave(e));
        }
    }

    static boolean temChave(ItsmProperties.Ssh cfg) {
        return (cfg.getChavePrivadaTexto() != null && !cfg.getChavePrivadaTexto().isBlank())
                || (cfg.getChavePrivada() != null && !cfg.getChavePrivada().isBlank());
    }

    static KeyProvider chave(SSHClient ssh, ItsmProperties.Ssh cfg) throws IOException {
        String texto = cfg.getChavePrivadaTexto();
        if (texto == null || texto.isBlank()) {
            texto = Files.readString(Path.of(cfg.getChavePrivada().trim()), StandardCharsets.UTF_8);
        }
        texto = texto.strip();
        if (texto.startsWith(PEM_PKCS8) && cfg.getChavePublica() != null && !cfg.getChavePublica().isBlank()) {
            // a que o CO-TI gera: PKCS#8 com a pública guardada ao lado
            try {
                String b64 = texto.replace(PEM_PKCS8, "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
                PrivateKey privada = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(b64)));
                String[] partes = cfg.getChavePublica().trim().split("\\s+");
                PublicKey publica = new Buffer.PlainBuffer(Base64.getDecoder().decode(partes[1])).readPublicKey();
                return ssh.loadKeys(new KeyPair(publica, privada));
            } catch (GeneralSecurityException | Buffer.BufferException | RuntimeException e) {
                throw new IOException("chave PKCS#8 inválida", e);
            }
        }
        return ssh.loadKeys(texto, null, null);
    }

    static String explicarChave(Throwable e) {
        String m = String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
        if (m.contains("password") || m.contains("passphrase") || m.contains("encrypted")) {
            return "chaves protegidas por senha não são aceitas; gere uma sem senha (ssh-keygen -N '')";
        }
        return e.getMessage();
    }

    // ------------------------------------------------------------------ comando

    static String comando(String script, String acao, String dadosJson) {
        if (!ACOES.contains(acao)) {
            throw new IllegalArgumentException("Ação não permitida: " + acao);
        }
        validarScript(script);
        String b64 = Base64.getEncoder().encodeToString(dadosJson.getBytes(StandardCharsets.UTF_8));
        return "powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File \"" + script + "\" -Acao " + acao
                + " -DadosB64 " + b64;
    }

    /** Só caminho absoluto do Windows, sem aspas nem nada que feche o argumento. */
    public static void validarScript(String script) {
        if (script == null || !script.matches("^[A-Za-z]:\\\\[\\w\\\\ .-]+\\.ps1$")) {
            throw new IllegalArgumentException("Caminho de script inválido: " + script + " (ex.: C:\\Scripts\\Executar_AD_Automatico.ps1)");
        }
    }

    static String ultimaLinhaJson(String texto) {
        String[] linhas = texto.split("\\R");
        for (int i = linhas.length - 1; i >= 0; i--) {
            String l = linhas[i].trim();
            if (l.startsWith("{") && l.endsWith("}")) {
                return l;
            }
        }
        return null;
    }

    @Override
    public String modo() {
        return "ssh";
    }

}
