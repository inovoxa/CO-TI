package cn.iocoder.yudao.module.itsm.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuração do ITSM ({@code coti.itsm.*}).
 */
@ConfigurationProperties(prefix = "coti.itsm")
@Data
public class ItsmProperties {

    /**
     * Matriz urgência × impacto → prioridade, no formato do GLPI ({"urgência": {"impacto": prioridade}}).
     * Vazia = matriz padrão do GLPI.
     */
    private Map<String, Map<String, Integer>> matrizPrioridade = new LinkedHashMap<>();

    /**
     * Dias até fechar sozinho um chamado solucionado sem resposta do solicitante (GLPI: autoclose_delay).
     * 0 = fecha na próxima verificação; negativo = nunca.
     */
    private int fechamentoAutomaticoDias = 7;

    /** Envia a pesquisa de satisfação ao fechar. */
    private boolean pesquisaSatisfacao = true;

    /**
     * Pasta onde está montada uma cópia de {@code files/} do GLPI (os anexos). Vazia = a importação não copia
     * arquivos. Só caminhos dentro dela são lidos.
     */
    private String importacaoPastaArquivos = "";

    /** Execução de operações no AD pedidas pelos formulários. */
    private Ad ad = new Ad();

    @Data
    public static class Ad {
        /** desligado (fica aguardando um técnico) | simulado (demonstração/testes) | ssh */
        private String modo = "desligado";
        /** Tentativas em falha de infraestrutura (rede, SSH) antes de marcar erro */
        private int tentativas = 3;
        private Ssh ssh = new Ssh();

        /** Cópia independente, para a tela aplicar por cima das variáveis de ambiente. */
        public Ad copia() {
            Ad c = new Ad();
            c.setModo(modo);
            c.setTentativas(tentativas);
            c.setSsh(ssh.copia());
            return c;
        }
    }

    @Data
    public static class Ssh {
        private String host;
        private int porta = 22;
        private String usuario;
        /** Caminho do arquivo da chave privada (variável de ambiente) */
        private String chavePrivada;
        /** A chave privada em texto (PEM ou OpenSSH), como a tela guarda; vale mais que o caminho */
        private String chavePrivadaTexto;
        /** A chave pública na linha do authorized_keys, quando conhecida */
        private String chavePublica;
        private String senha;
        /** Impressão digital da chave do servidor, ex.: SHA256:abc... (obrigatória) */
        private String impressaoDigital;
        private String script = "C:\\Scripts\\Executar_AD_Automatico.ps1";
        private int tempoLimiteSeg = 120;

        public Ssh copia() {
            Ssh c = new Ssh();
            c.setHost(host);
            c.setPorta(porta);
            c.setUsuario(usuario);
            c.setChavePrivada(chavePrivada);
            c.setChavePrivadaTexto(chavePrivadaTexto);
            c.setChavePublica(chavePublica);
            c.setSenha(senha);
            c.setImpressaoDigital(impressaoDigital);
            c.setScript(script);
            c.setTempoLimiteSeg(tempoLimiteSeg);
            return c;
        }
    }

}
