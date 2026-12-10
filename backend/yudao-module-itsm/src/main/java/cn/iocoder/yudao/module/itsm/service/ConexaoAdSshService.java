package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.identidade.seguranca.CifradorSegredos;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAd;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSimulado;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSsh;
import cn.iocoder.yudao.module.itsm.config.ItsmProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.common.DisconnectReason;
import net.schmizz.sshj.transport.TransportException;
import net.schmizz.sshj.userauth.UserAuthException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.util.*;

/**
 * Conexão SSH com o servidor Windows que roda o script do AD, configurada na tela "Conexão SSH com o AD".
 *
 * <p>Sem nada salvo na tela, vale o que veio das variáveis {@code CO_TI_AD_EXECUCAO} e {@code CO_TI_AD_SSH_*}. Depois do
 * primeiro "Salvar", vale a tela. A chave privada e a senha ficam cifradas com a chave-mestra e nunca voltam para o navegador:
 * a chave gerada na tela vai e volta cifrada até ser salva. Cada backend confere a cada 30 s se a configuração mudou e passa a
 * usar a nova, sem reiniciar.
 */
@Slf4j
@Service
public class ConexaoAdSshService {

    private static final String CONTEXTO_CHAVE = "ad-ssh:chave";
    private static final String CONTEXTO_SENHA = "ad-ssh:senha";
    private static final String CONTEXTO_GERADA = "ad-ssh:gerada";
    private static final Set<String> MODOS = Set.of("desligado", "simulado", "ssh");

    @Resource
    private ItsmProperties ambiente;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private CifradorSegredos cifrador;

    /** O que a tela mostra e salva. Chave e senha vão à parte e só mudam quando informadas. */
    @Data
    public static class Dados {
        /** desligado | simulado | ssh */
        private String modo;
        private String host;
        private Integer porta;
        private String usuario;
        /** chave | senha */
        private String autenticacao;
        private String impressaoDigital;
        private String script;
        private Integer tempoLimiteSeg;
        private Integer tentativas;
    }

    /** Chave ou senha nova vinda da tela; tudo vazio mantém o que está salvo. */
    @Data
    public static class Segredos {
        private String senha;
        /** Chave privada colada (OpenSSH ou PEM, sem senha) */
        private String chavePrivada;
        /** A chave gerada em "Gerar chave", ainda cifrada */
        private String chaveGerada;
    }

    public record Tela(Dados dados, boolean chaveSalva, String chavePublica, String chaveArquivo, boolean senhaSalva,
                       String origem, String atualizadoPor, Date atualizadoEm, String modoEmUso, String erroConfiguracao) {
    }

    public record ChaveGerada(String chavePublica, String chaveGerada) {
    }

    public record Teste(boolean ok, List<String> etapas, String erro) {
    }

    private record Estado(ItsmProperties.Ad props, ExecutorAd executor, String erro, Timestamp versao) {
    }

    private volatile Estado estado;

    // ------------------------------------------------------------------ leitura

    /** A configuração em vigor (tela por cima das variáveis de ambiente). */
    public ItsmProperties.Ad atual() {
        return estado().props();
    }

    /** Quem roda as operações agora; vazio com a automação desligada ou a configuração incompleta. */
    public ExecutorAd executor() {
        return estado().executor();
    }

    public String modo() {
        ExecutorAd e = executor();
        return e == null ? "desligado" : e.modo();
    }

    private Estado estado() {
        Estado e = estado;
        if (e == null) {
            synchronized (this) {
                if (estado == null) {
                    estado = carregar();
                }
                e = estado;
            }
        }
        return e;
    }

    /** Confere se a configuração mudou (em outra instância ou direto no banco). */
    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void conferirMudanca() {
        Estado e = estado;
        if (e != null && !Objects.equals(e.versao(), versaoNoBanco())) {
            recarregar();
        }
    }

    public Tela tela() {
        Map<String, Object> linha = linha();
        Estado e = estado();
        ItsmProperties.Ad p = e.props();
        ItsmProperties.Ssh s = p.getSsh();
        Dados d = new Dados();
        d.setModo(p.getModo());
        d.setHost(s.getHost());
        d.setPorta(s.getPorta());
        d.setUsuario(s.getUsuario());
        d.setAutenticacao(temChave(s) || (s.getSenha() == null || s.getSenha().isEmpty()) ? "chave" : "senha");
        if (linha != null) {
            d.setAutenticacao((String) linha.get("autenticacao"));
        }
        d.setImpressaoDigital(s.getImpressaoDigital());
        d.setScript(s.getScript());
        d.setTempoLimiteSeg(s.getTempoLimiteSeg());
        d.setTentativas(p.getTentativas());

        boolean chaveSalva;
        String publica = null;
        String arquivo = null;
        boolean senhaSalva;
        if (linha != null) {
            chaveSalva = linha.get("chave_privada") != null;
            publica = (String) linha.get("chave_publica");
            senhaSalva = linha.get("senha") != null;
        } else {
            arquivo = vazio(ambiente.getAd().getSsh().getChavePrivada()) ? null : ambiente.getAd().getSsh().getChavePrivada();
            chaveSalva = arquivo != null;
            senhaSalva = !vazio(ambiente.getAd().getSsh().getSenha());
            if (arquivo != null) {
                try {
                    publica = ExecutorAdSsh.publicaDe(Files.readString(Path.of(arquivo), StandardCharsets.UTF_8), null, null);
                } catch (Exception ex) {
                    // a tela só deixa de mostrar a pública; o erro aparece no teste
                }
            }
        }
        return new Tela(d, chaveSalva, publica, arquivo, senhaSalva, linha == null ? "ambiente" : "tela",
                linha == null ? null : (String) linha.get("updater"), linha == null ? null : (Date) linha.get("update_time"),
                e.executor() == null ? "desligado" : e.executor().modo(), e.erro());
    }

    // ------------------------------------------------------------------ chave

    /** Um par novo. A privada volta cifrada: só serve para testar e salvar nesta instalação. */
    public ChaveGerada gerarChave() {
        ExecutorAdSsh.ParDeChaves par = ExecutorAdSsh.gerarChave("co-ti");
        String token = cifrador.cifrar(JsonUtils.toJsonString(Map.of("privada", par.privadaPem(), "publica", par.publicaOpenSsh())),
                CONTEXTO_GERADA);
        return new ChaveGerada(par.publicaOpenSsh(), token);
    }

    /** A chave que o servidor apresenta, para conferir e preencher a impressão digital. */
    public ExecutorAdSsh.ChaveDoServidor chaveDoServidor(String host, Integer porta) {
        if (vazio(host)) {
            throw new IllegalArgumentException("Informe o servidor primeiro");
        }
        try {
            return ExecutorAdSsh.chaveDoServidor(host, porta == null ? 22 : porta);
        } catch (Exception e) {
            throw new IllegalArgumentException(explicar(e, host, porta == null ? 22 : porta, null));
        }
    }

    // ------------------------------------------------------------------ gravação

    /** @return o que mudou, para a auditoria (sem valores de chave nem senha) */
    public List<String> salvar(Dados d, Segredos segredos, String updater) {
        ItsmProperties.Ad antes = atual();
        Novo novo = resolver(d, segredos);
        if ("ssh".equals(novo.props().getModo())) {
            try {
                ExecutorAdSsh.validar(novo.props().getSsh());
            } catch (IllegalStateException e) {
                throw new IllegalArgumentException(e.getMessage());
            }
        }
        jdbcTemplate.update("""
                        INSERT INTO itsm.ad_ssh_config (id, modo, host, porta, usuario, autenticacao, chave_privada, chave_publica, senha,
                            impressao_digital, script, tempo_limite_seg, tentativas, updater, update_time)
                        VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())
                        ON CONFLICT (id) DO UPDATE SET modo = EXCLUDED.modo, host = EXCLUDED.host, porta = EXCLUDED.porta,
                            usuario = EXCLUDED.usuario, autenticacao = EXCLUDED.autenticacao, chave_privada = EXCLUDED.chave_privada,
                            chave_publica = EXCLUDED.chave_publica, senha = EXCLUDED.senha, impressao_digital = EXCLUDED.impressao_digital,
                            script = EXCLUDED.script, tempo_limite_seg = EXCLUDED.tempo_limite_seg, tentativas = EXCLUDED.tentativas,
                            updater = EXCLUDED.updater, update_time = now()""",
                novo.props().getModo(), limpar(d.getHost()), novo.props().getSsh().getPorta(), limpar(d.getUsuario()),
                novo.autenticacao(), novo.chaveTexto() == null ? null : cifrador.cifrar(novo.chaveTexto(), CONTEXTO_CHAVE),
                novo.chavePublica(), novo.senha() == null ? null : cifrador.cifrar(novo.senha(), CONTEXTO_SENHA),
                limpar(d.getImpressaoDigital()), novo.props().getSsh().getScript(), novo.props().getSsh().getTempoLimiteSeg(),
                novo.props().getTentativas(), updater);
        recarregar();
        List<String> mudou = diferencas(antes, atual());
        if (novo.chaveNova()) {
            mudou.add("chave");
        }
        if (novo.senhaNova()) {
            mudou.add("senha");
        }
        return mudou;
    }

    /**
     * Testa o que está na tela, sem salvar: conecta, confere a impressão digital, entra com a conta de serviço e confere no
     * servidor o script, o coti-ad.config.json e o módulo ActiveDirectory. Não altera nada no AD.
     */
    public Teste testar(Dados d, Segredos segredos) {
        List<String> etapas = new ArrayList<>();
        ItsmProperties.Ssh s;
        try {
            s = resolver(d, segredos).props().getSsh();
            ExecutorAdSsh.validar(s);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return new Teste(false, etapas, e.getMessage());
        }
        String etapa = "abrir";
        try (SSHClient ssh = ExecutorAdSsh.abrir(s)) {
            etapas.add("Conectou em " + s.getHost() + ":" + s.getPorta() + " e a impressão digital do servidor confere");
            etapa = "entrar";
            ExecutorAdSsh.entrar(ssh, s);
            etapas.add("Entrou como " + s.getUsuario() + (temChave(s) ? " com a chave" : " com a senha"));
            etapa = "diagnosticar";
            Map<String, Object> r = ExecutorAdSsh.diagnosticar(ssh, s);
            etapas.add("PowerShell respondeu em " + r.getOrDefault("computador", "?") + " como " + r.getOrDefault("usuario", "?"));
            if (!Boolean.TRUE.equals(r.get("script"))) {
                return new Teste(false, etapas, "O script não está em " + s.getScript() + ". Copie o Executar_AD_Automatico.ps1 da pasta deploy/ad");
            }
            etapas.add("Script encontrado em " + s.getScript());
            if (!Boolean.TRUE.equals(r.get("config"))) {
                return new Teste(false, etapas, "Falta o coti-ad.config.json na pasta do script (copie o coti-ad.config.exemplo.json e ajuste)");
            }
            if (r.get("configErro") != null) {
                return new Teste(false, etapas, "coti-ad.config.json: " + r.get("configErro"));
            }
            etapas.add("coti-ad.config.json em ordem (domínio " + r.get("dominio") + ")");
            if (!Boolean.TRUE.equals(r.get("moduloAd"))) {
                return new Teste(false, etapas, "O módulo ActiveDirectory do PowerShell não está instalado nesse servidor (RSAT: Active Directory)");
            }
            if (r.get("adErro") != null || r.get("dominioAd") == null) {
                return new Teste(false, etapas, "A conta " + s.getUsuario() + " não conseguiu ler o domínio: " + r.get("adErro"));
            }
            etapas.add("Módulo ActiveDirectory carregado; a conta enxerga o domínio " + r.get("dominioAd"));
            return new Teste(true, etapas, null);
        } catch (Exception e) {
            log.info("[testar][falhou em {}: {}]", etapa, e.toString());
            return new Teste(false, etapas, explicar(e, s.getHost(), s.getPorta(), s.getUsuario()));
        }
    }

    // ------------------------------------------------------------------ interno

    /** O que a tela pede, já com a chave e a senha que valerão (as novas ou as salvas). */
    private record Novo(ItsmProperties.Ad props, String autenticacao, String chaveTexto, String chavePublica, String senha,
                        boolean chaveNova, boolean senhaNova) {
    }

    private Novo resolver(Dados d, Segredos sg) {
        String modo = d.getModo() == null ? "desligado" : d.getModo().trim();
        if (!MODOS.contains(modo)) {
            throw new IllegalArgumentException("Modo inválido: " + modo);
        }
        String autenticacao = "senha".equals(d.getAutenticacao()) ? "senha" : "chave";
        int porta = d.getPorta() == null ? 22 : d.getPorta();
        if (porta < 1 || porta > 65535) {
            throw new IllegalArgumentException("Porta inválida");
        }
        String script = vazio(d.getScript()) ? new ItsmProperties.Ssh().getScript() : d.getScript().trim();
        ExecutorAdSsh.validarScript(script);
        int tempo = d.getTempoLimiteSeg() == null ? 120 : d.getTempoLimiteSeg();
        int tentativas = d.getTentativas() == null ? 3 : d.getTentativas();
        if (tempo < 10 || tempo > 3600) {
            throw new IllegalArgumentException("Tempo limite entre 10 e 3600 segundos");
        }
        if (tentativas < 1 || tentativas > 10) {
            throw new IllegalArgumentException("Tentativas entre 1 e 10");
        }
        Segredos s = sg == null ? new Segredos() : sg;

        // chave: a gerada, a colada ou a que já vale
        String chaveTexto;
        String chavePublica;
        boolean chaveNova = false;
        if (!vazio(s.getChaveGerada())) {
            Map<String, String> par;
            try {
                par = JsonUtils.parseObject(cifrador.decifrar(s.getChaveGerada(), CONTEXTO_GERADA), new TypeReference<Map<String, String>>() {
                });
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("A chave gerada não vale mais (a chave-mestra mudou?). Gere outra");
            }
            chaveTexto = par.get("privada");
            chavePublica = par.get("publica");
            chaveNova = true;
        } else if (!vazio(s.getChavePrivada())) {
            chaveTexto = s.getChavePrivada().strip() + "\n";
            chavePublica = ExecutorAdSsh.publicaDe(chaveTexto, null, "co-ti");
            chaveNova = true;
        } else {
            String texto = null;
            String pub = null;
            try {
                texto = chaveAtual();
                pub = texto == null ? null : publicaAtual(texto);
            } catch (RuntimeException e) {
                if ("chave".equals(autenticacao)) {
                    throw e;
                }
                // com senha, uma chave antiga ilegível não impede salvar
            }
            chaveTexto = texto;
            chavePublica = pub;
        }
        String senha = vazio(s.getSenha()) ? senhaAtual() : s.getSenha();

        ItsmProperties.Ad p = ambiente.getAd().copia();
        p.setModo(modo);
        p.setTentativas(tentativas);
        ItsmProperties.Ssh ssh = p.getSsh();
        ssh.setHost(limpar(d.getHost()));
        ssh.setPorta(porta);
        ssh.setUsuario(limpar(d.getUsuario()));
        ssh.setImpressaoDigital(limpar(d.getImpressaoDigital()));
        ssh.setScript(script);
        ssh.setTempoLimiteSeg(tempo);
        ssh.setChavePrivada(null);
        if ("chave".equals(autenticacao)) {
            ssh.setChavePrivadaTexto(chaveTexto);
            ssh.setChavePublica(chavePublica);
            ssh.setSenha(null);
        } else {
            ssh.setChavePrivadaTexto(null);
            ssh.setChavePublica(null);
            ssh.setSenha(senha);
        }
        return new Novo(p, autenticacao, chaveTexto, chavePublica, senha, chaveNova, !vazio(s.getSenha()));
    }

    /** A chave privada que vale hoje: a da tela ou, antes do primeiro "Salvar", o arquivo da variável de ambiente. */
    private String chaveAtual() {
        Map<String, Object> l = linha();
        if (l != null) {
            String cifrada = (String) l.get("chave_privada");
            return cifrada == null ? null : cifrador.decifrar(cifrada, CONTEXTO_CHAVE);
        }
        String arquivo = ambiente.getAd().getSsh().getChavePrivada();
        if (vazio(arquivo)) {
            return null;
        }
        try {
            return Files.readString(Path.of(arquivo.trim()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("Não deu para ler a chave em " + arquivo + ": " + e.getMessage());
        }
    }

    private String publicaAtual(String chaveTexto) {
        Map<String, Object> l = linha();
        String publica = l == null ? null : (String) l.get("chave_publica");
        return publica != null ? publica : ExecutorAdSsh.publicaDe(chaveTexto, null, null);
    }

    private String senhaAtual() {
        Map<String, Object> l = linha();
        if (l != null) {
            String cifrada = (String) l.get("senha");
            return cifrada == null ? null : cifrador.decifrar(cifrada, CONTEXTO_SENHA);
        }
        return vazio(ambiente.getAd().getSsh().getSenha()) ? null : ambiente.getAd().getSsh().getSenha();
    }

    private synchronized void recarregar() {
        estado = carregar();
        log.info("[recarregar][automação no AD: modo {}]", estado.executor() == null ? "desligado" : estado.executor().modo());
    }

    private Estado carregar() {
        Map<String, Object> l = linha();
        ItsmProperties.Ad p = ambiente.getAd().copia();
        Timestamp versao = null;
        if (l != null) {
            versao = (Timestamp) l.get("update_time");
            p.setModo((String) l.get("modo"));
            p.setTentativas(((Number) l.get("tentativas")).intValue());
            ItsmProperties.Ssh s = p.getSsh();
            s.setHost((String) l.get("host"));
            s.setPorta(((Number) l.get("porta")).intValue());
            s.setUsuario((String) l.get("usuario"));
            s.setImpressaoDigital((String) l.get("impressao_digital"));
            s.setScript((String) l.get("script"));
            s.setTempoLimiteSeg(((Number) l.get("tempo_limite_seg")).intValue());
            s.setChavePrivada(null);
            s.setChavePrivadaTexto(null);
            s.setChavePublica(null);
            s.setSenha(null);
            try {
                if ("senha".equals(l.get("autenticacao"))) {
                    String cifrada = (String) l.get("senha");
                    s.setSenha(cifrada == null ? null : cifrador.decifrar(cifrada, CONTEXTO_SENHA));
                } else {
                    String cifrada = (String) l.get("chave_privada");
                    s.setChavePrivadaTexto(cifrada == null ? null : cifrador.decifrar(cifrada, CONTEXTO_CHAVE));
                    s.setChavePublica((String) l.get("chave_publica"));
                }
            } catch (RuntimeException e) {
                log.error("[carregar][não foi possível decifrar a chave ou a senha da conexão SSH com o AD: a chave-mestra mudou?]", e);
                return new Estado(p, null, "Não foi possível decifrar a chave ou a senha salvas (a chave-mestra mudou?). Informe de novo e salve",
                        versao);
            }
        }
        try {
            ExecutorAd executor = switch (p.getModo() == null ? "desligado" : p.getModo()) {
                case "simulado" -> new ExecutorAdSimulado();
                case "ssh" -> new ExecutorAdSsh(p.getSsh());
                default -> null;
            };
            return new Estado(p, executor, null, versao);
        } catch (IllegalStateException | IllegalArgumentException e) {
            // configuração incompleta não derruba o portal: a automação fica desligada e o motivo aparece na tela
            log.error("[carregar][automação no AD desligada: {}]", e.getMessage());
            return new Estado(p, null, e.getMessage(), versao);
        }
    }

    private Map<String, Object> linha() {
        List<Map<String, Object>> l = jdbcTemplate.queryForList("SELECT * FROM itsm.ad_ssh_config WHERE id = 1");
        return l.isEmpty() ? null : l.get(0);
    }

    private Timestamp versaoNoBanco() {
        List<Timestamp> l = jdbcTemplate.queryForList("SELECT update_time FROM itsm.ad_ssh_config WHERE id = 1", Timestamp.class);
        return l.isEmpty() ? null : l.get(0);
    }

    private static List<String> diferencas(ItsmProperties.Ad a, ItsmProperties.Ad b) {
        List<String> m = new ArrayList<>();
        if (!Objects.equals(a.getModo(), b.getModo())) {
            m.add("modo: " + a.getModo() + " → " + b.getModo());
        }
        ItsmProperties.Ssh x = a.getSsh();
        ItsmProperties.Ssh y = b.getSsh();
        if (!Objects.equals(x.getHost(), y.getHost())) {
            m.add("host");
        }
        if (x.getPorta() != y.getPorta()) {
            m.add("porta");
        }
        if (!Objects.equals(x.getUsuario(), y.getUsuario())) {
            m.add("usuario");
        }
        if (!Objects.equals(x.getImpressaoDigital(), y.getImpressaoDigital())) {
            m.add("impressao_digital");
        }
        if (!Objects.equals(x.getScript(), y.getScript())) {
            m.add("script");
        }
        if (x.getTempoLimiteSeg() != y.getTempoLimiteSeg()) {
            m.add("tempo_limite");
        }
        if (a.getTentativas() != b.getTentativas()) {
            m.add("tentativas");
        }
        if (temChave(x) != temChave(y)) {
            m.add("autenticacao");
        }
        return m;
    }

    /** Mensagem para a tela, em português, dizendo o que fazer. */
    static String explicar(Throwable e, String host, int porta, String usuario) {
        for (Throwable c = e; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof UnknownHostException) {
                return "O nome " + host + " não foi encontrado no DNS. Confira o nome ou use o IP";
            }
            if (c instanceof ConnectException) {
                return "Nada atendeu em " + host + ":" + porta + ". O serviço sshd está rodando? O firewall do Windows libera a porta " + porta + "?";
            }
            if (c instanceof NoRouteToHostException) {
                return "Sem rota até " + host + ". Confira a rede e o firewall entre o CO-TI e o servidor";
            }
            if (c instanceof SocketTimeoutException) {
                return "O servidor " + host + ":" + porta + " não respondeu a tempo. Confira o firewall e se o endereço está certo";
            }
            if (c instanceof TransportException t && t.getDisconnectReason() == DisconnectReason.HOST_KEY_NOT_VERIFIABLE) {
                return "A impressão digital do servidor não confere. Se o servidor foi reinstalado ou trocou de chave, use \"Buscar impressão digital\" "
                        + "e confira com quem administra o servidor; se não, alguém pode estar no meio do caminho";
            }
            if (c instanceof UserAuthException) {
                return "O servidor recusou a conta " + usuario + ". Com chave: a pública está no authorized_keys certo? (conta administradora do "
                        + "Windows usa C:\\ProgramData\\ssh\\administrators_authorized_keys). Com senha: está certa e a conta não está bloqueada?";
            }
        }
        String m = e.getMessage();
        return m == null || m.isBlank() ? e.getClass().getSimpleName() : m;
    }

    private static boolean temChave(ItsmProperties.Ssh s) {
        return !vazio(s.getChavePrivadaTexto()) || !vazio(s.getChavePrivada());
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }

    private static String limpar(String s) {
        return vazio(s) ? null : s.trim();
    }

}
