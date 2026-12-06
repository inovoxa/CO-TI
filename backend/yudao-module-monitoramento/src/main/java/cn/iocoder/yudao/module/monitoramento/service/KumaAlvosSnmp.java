package cn.iocoder.yudao.module.monitoramento.service;

import cn.iocoder.yudao.module.inventario.service.AlvosSnmpExternos;
import cn.iocoder.yudao.module.monitoramento.dal.dataobject.KumaServidorDO;
import cn.iocoder.yudao.module.monitoramento.dal.mysql.MonKumaServidorMapper;
import cn.iocoder.yudao.module.monitoramento.service.verificador.ClienteKuma;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Switches que o Uptime Kuma acompanha por SNMP viram alvos da varredura do inventário: o Kuma só lê um valor (está no
 * ar?), o CO-TI lê a tabela de MACs e o LLDP de cada um para o mapa de impacto. Vale para todos os Kuma cadastrados em
 * Monitores → "Uptime Kuma ao vivo", mesmo sem acompanhar os monitores no CO-TI.
 */
@Component
@Slf4j
public class KumaAlvosSnmp implements AlvosSnmpExternos {

    private static final Pattern IPV4 = Pattern.compile("(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}");
    private static final Pattern NOME_DE_HOST = Pattern.compile("[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*");

    @Resource
    private MonKumaServidorMapper monKumaServidorMapper;
    @Resource
    private ClienteKuma clienteKuma;

    /** Última leitura: as telas usam esta, para não esperar um Kuma fora do ar (até 20 s cada) */
    private volatile List<Alvo> guardados = List.of();

    /** Renova a leitura guardada a cada 5 minutos */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void atualizar() {
        try {
            alvos();
        } catch (RuntimeException e) {
            log.warn("[kuma] não foi possível ler os monitores SNMP: {}", e.getMessage());
        }
    }

    @Override
    public List<Alvo> guardados() {
        return guardados;
    }

    @Override
    public List<Alvo> alvos() {
        guardados = ler();
        return guardados;
    }

    /** Por servidor, a última leitura que deu certo: Kuma fora do ar não tira os switches dele da varredura */
    private final Map<Long, List<Alvo>> ultimaBoa = new java.util.concurrent.ConcurrentHashMap<>();

    private List<Alvo> ler() {
        List<Alvo> res = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        Set<Long> existentes = new HashSet<>();
        for (KumaServidorDO s : monKumaServidorMapper.selectList()) {
            existentes.add(s.getId());
            List<Alvo> deste;
            try {
                deste = new ArrayList<>();
                for (ClienteKuma.MonitorKuma k : clienteKuma.monitores(s, false)) {
                    if (!"snmp".equalsIgnoreCase(k.tipo())) {
                        continue;
                    }
                    String ip = ip(k.host());
                    if (ip != null) {
                        deste.add(new Alvo(ip, "Kuma " + s.getNome(), k.nome(), k.estado()));
                    }
                }
                ultimaBoa.put(s.getId(), deste);
            } catch (RuntimeException e) {
                log.info("[kuma] {}: sem os monitores SNMP agora, vale a última leitura ({})", s.getNome(), e.getMessage());
                // sem saber o estado de agora: só o IP e o nome
                deste = ultimaBoa.getOrDefault(s.getId(), List.of()).stream()
                        .map(a -> new Alvo(a.ip(), a.origem(), a.nome(), null)).toList();
            }
            for (Alvo a : deste) {
                if (vistos.add(a.ip())) {
                    res.add(a);
                }
            }
        }
        ultimaBoa.keySet().retainAll(existentes);
        return res;
    }

    /** IPv4 do host do monitor; nome de host é resolvido pelo DNS do servidor. Null se não der. */
    static String ip(String host) {
        if (host == null) {
            return null;
        }
        String h = host.trim();
        if (IPV4.matcher(h).matches()) {
            return h;
        }
        if (h.isEmpty() || "null".equals(h) || !NOME_DE_HOST.matcher(h).matches()) {
            return null;
        }
        try {
            for (InetAddress a : InetAddress.getAllByName(h)) {
                if (a.getAddress().length == 4) {
                    return a.getHostAddress();
                }
            }
        } catch (UnknownHostException e) {
            log.debug("[kuma] {} não resolve no DNS", h);
        }
        return null;
    }

}
