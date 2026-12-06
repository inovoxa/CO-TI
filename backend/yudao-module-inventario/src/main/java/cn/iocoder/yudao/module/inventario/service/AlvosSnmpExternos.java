package cn.iocoder.yudao.module.inventario.service;

import java.util.List;

/**
 * IPs que outro módulo sabe que respondem SNMP e que a varredura do inventário deve consultar. O monitoramento
 * implementa com os monitores do tipo SNMP do Uptime Kuma: o Kuma diz quem é switch, o CO-TI lê as portas e o LLDP.
 */
public interface AlvosSnmpExternos {

    /**
     * @param ip     endereço a consultar
     * @param origem de onde veio, para a tela (ex.: "Kuma prefeitura")
     * @param nome   nome do monitor lá
     * @param estado 0 fora, 1 no ar, 2 pendente, 3 manutenção; null = ainda não verificado
     */
    record Alvo(String ip, String origem, String nome, Integer estado) {
    }

    /** Os alvos de agora (pode demorar: lê a fonte). Falha numa fonte não pode derrubar a varredura: devolva o que conseguiu. */
    List<Alvo> alvos();

    /** Para as telas: a última leitura guardada, sem esperar a fonte. */
    default List<Alvo> guardados() {
        return alvos();
    }

}
