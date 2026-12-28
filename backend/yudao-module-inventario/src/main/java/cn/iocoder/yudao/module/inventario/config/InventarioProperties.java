package cn.iocoder.yudao.module.inventario.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuração do inventário ({@code coti.inventario.*}).
 */
@ConfigurationProperties(prefix = "coti.inventario")
@Data
public class InventarioProperties {

    /**
     * Redes de onde os agentes podem mandar inventário (CIDR). Vazio = qualquer origem (não recomendado: o endpoint
     * dos agentes não tem login do portal).
     */
    private List<String> agenteRedes = new ArrayList<>(List.of("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8"));

    /** Usuário e senha (HTTP Basic) que os agentes informam (/USER e /PWD no agente Windows). Vazio = sem senha. */
    private String agenteUsuario = "";
    private String agenteSenha = "";

    /** De quantas em quantas horas o agente pergunta se deve inventariar (PROLOG_FREQ). */
    private int prologoHoras = 12;

    /** Intervalo mínimo entre dois inventários da mesma máquina (dias); 0 = sempre que o agente perguntar. */
    private int inventarioDias = 0;

    /** Sem contato há mais que isto (dias): o ativo aparece como "sem comunicação". */
    private int semContatoDias = 30;

    /** Por quantos dias o registro de cada envio dos agentes fica guardado (aba "Envios"). */
    private int enviosDias = 30;

    /**
     * Limpeza automática: máquina de agente sem contato há mais que isto (dias) passa para "baixado". 0 = desligado (a
     * equipe dá baixa pela aba "Limpeza"). Se a máquina voltar a mandar inventário, volta para "em uso".
     */
    private int baixaAutomaticaDias = 0;

    /** De quanto em quanto tempo os alertas são reavaliados (ms); 0 = só pelo botão "Avaliar agora". */
    private long alertasIntervaloMs = 15 * 60 * 1000L;

    /** Descoberta de rede: um agente OCS por sub-rede varre a rede (ARP/ICMP) e manda o que achou. */
    private boolean ipdiscover = true;
    /**
     * Quantos agentes varrem cada sub-rede. Dois por padrão: a descoberta não depende de uma máquina só (desligada,
     * trocada ou fora da rede, a outra continua varrendo até alguém assumir a vaga).
     */
    private int ipdiscoverPorRede = 2;
    /** Pausa entre os pacotes da varredura (ms), como no OCS */
    private int ipdiscoverLatencia = 100;
    /** Sub-redes que podem ser varridas (CIDR); vazio = todas as que os agentes informarem, menos link-local */
    private List<String> ipdiscoverRedes = new ArrayList<>();
    /** Telefone IP que a descoberta acha (reconhecido pelo MAC) vira ativo sozinho; ignorados ficam de fora */
    private boolean telefonesAutomatico = true;

    /** Varredura SNMP de impressoras e equipamentos de rede (ms); 0 = só pelo botão "Varrer agora". */
    private long snmpIntervaloMs = 6 * 60 * 60 * 1000L;
    /** Espera por resposta de cada pacote SNMP (ms) */
    private int snmpTempoLimiteMs = 1500;

    /** Pasta dos fragmentos dos pacotes (volume persistente) */
    private String pacotesPasta = "arquivos/pacotes";
    /** host[:porta]/caminho de onde os agentes baixam (INFO_LOC/PACK_LOC); vazio = endereço público do portal + /download */
    private String pacotesEndereco = "";
    /** Protocolo dos fragmentos (o arquivo info é sempre HTTPS no agente) */
    private String pacotesProtocolo = "HTTPS";
    private int pacoteMaxMb = 2048;
    private int pacoteFragmentoKb = 1024;

}
