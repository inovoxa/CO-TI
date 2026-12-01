package cn.iocoder.yudao.module.inventario.dominio;

import java.util.*;

/**
 * Portas de um switch pelo SNMP: em que porta aparece cada MAC (BRIDGE-MIB e Q-BRIDGE-MIB) e quem está do outro lado
 * pelo LLDP. Só regras: o cliente SNMP lê as tabelas e entrega aqui.
 *
 * <p>Um MAC aparece em várias portas quando há switches em cascata (na porta de subida ele aparece junto com dezenas de
 * outros). Por isso cada porta leva quantos MACs tem: a porta "de verdade" de uma máquina é a com menos MACs.
 */
public final class PortasSwitch {

    // BRIDGE-MIB
    public static final String BASE_PORTA_IFINDEX = "1.3.6.1.2.1.17.1.4.1.2";
    public static final String FDB_PORTA = "1.3.6.1.2.1.17.4.3.1.2";
    // Q-BRIDGE-MIB (switches com VLAN: índice = VLAN + MAC)
    public static final String QFDB_PORTA = "1.3.6.1.2.1.17.7.1.2.2.1.2";
    // IF-MIB (nome curto da porta: Gi1/0/12, ge-0/0/3...)
    public static final String IF_NOME = "1.3.6.1.2.1.31.1.1.1.1";
    // LLDP-MIB
    public static final String LLDP_REM_NOME = "1.0.8802.1.1.2.1.4.1.1.9";
    public static final String LLDP_REM_PORTA_ID = "1.0.8802.1.1.2.1.4.1.1.7";
    public static final String LLDP_REM_PORTA_DESCR = "1.0.8802.1.1.2.1.4.1.1.8";
    public static final String LLDP_LOC_PORTA_ID = "1.0.8802.1.1.2.1.3.7.1.3";
    public static final String LLDP_LOC_PORTA_DESCR = "1.0.8802.1.1.2.1.3.7.1.4";

    public static final List<String> TABELAS = List.of(BASE_PORTA_IFINDEX, FDB_PORTA, QFDB_PORTA, IF_NOME, LLDP_REM_NOME,
            LLDP_REM_PORTA_ID, LLDP_REM_PORTA_DESCR, LLDP_LOC_PORTA_ID, LLDP_LOC_PORTA_DESCR);

    public record PortaMac(String porta, Integer ifIndex, String mac, Integer vlan, int macsNaPorta) {
    }

    public record Vizinho(String porta, String nome, String portaRemota) {
    }

    public record Resultado(List<PortaMac> macs, List<Vizinho> vizinhos) {
    }

    private PortasSwitch() {
    }

    /**
     * @param t      coluna (OID) → índice → valor, como o cliente SNMP entrega
     * @param ifDescr descrição das interfaces (ifDescr), para a porta sem ifName
     */
    public static Resultado interpretar(Map<String, Map<String, String>> t, Map<String, String> ifDescr) {
        Map<String, String> baseIf = t.getOrDefault(BASE_PORTA_IFINDEX, Map.of());
        Map<String, String> ifNome = t.getOrDefault(IF_NOME, Map.of());

        // MAC → (porta da bridge, VLAN). O Q-BRIDGE (com VLAN) vale mais que o BRIDGE simples.
        Map<String, Object[]> vistos = new LinkedHashMap<>();
        t.getOrDefault(QFDB_PORTA, Map.of()).forEach((indice, porta) -> {
            String[] p = indice.split("\\.");
            if (p.length == 7) {
                String mac = mac(Arrays.copyOfRange(p, 1, 7));
                Integer vlan = inteiro(p[0]);
                Integer bp = inteiro(porta);
                if (mac != null && bp != null && bp > 0) {
                    vistos.put(mac + "|" + bp, new Object[]{mac, bp, vlan});
                }
            }
        });
        t.getOrDefault(FDB_PORTA, Map.of()).forEach((indice, porta) -> {
            String mac = mac(indice.split("\\."));
            Integer bp = inteiro(porta);
            if (mac != null && bp != null && bp > 0) {
                vistos.putIfAbsent(mac + "|" + bp, new Object[]{mac, bp, null});
            }
        });

        Map<String, Set<String>> macsPorPorta = new HashMap<>();
        List<Object[]> linhas = new ArrayList<>();
        for (Object[] v : vistos.values()) {
            int bp = (Integer) v[1];
            Integer ifIndex = Optional.ofNullable(inteiro(baseIf.get(String.valueOf(bp)))).orElse(bp);
            String porta = nomePorta(ifIndex, ifNome, ifDescr, "porta " + bp);
            macsPorPorta.computeIfAbsent(porta, k -> new HashSet<>()).add((String) v[0]);
            linhas.add(new Object[]{porta, ifIndex, v[0], v[2]});
        }
        List<PortaMac> macs = linhas.stream()
                .map(l -> new PortaMac((String) l[0], (Integer) l[1], (String) l[2], (Integer) l[3], macsPorPorta.get((String) l[0]).size()))
                .sorted(Comparator.comparing(PortaMac::ifIndex, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PortaMac::mac))
                .toList();

        // LLDP: índice = timeMark.portaLocal.índice
        Map<String, String> locDescr = t.getOrDefault(LLDP_LOC_PORTA_DESCR, Map.of());
        Map<String, String> locId = t.getOrDefault(LLDP_LOC_PORTA_ID, Map.of());
        Map<String, String> remPortaId = t.getOrDefault(LLDP_REM_PORTA_ID, Map.of());
        Map<String, String> remPortaDescr = t.getOrDefault(LLDP_REM_PORTA_DESCR, Map.of());
        List<Vizinho> vizinhos = new ArrayList<>();
        t.getOrDefault(LLDP_REM_NOME, Map.of()).forEach((indice, nome) -> {
            String[] p = indice.split("\\.");
            if (p.length < 3 || nome == null || nome.isBlank()) {
                return;
            }
            String local = p[1];
            String porta = Optional.ofNullable(vazio(locDescr.get(local))).or(() -> Optional.ofNullable(vazio(locId.get(local))))
                    .orElseGet(() -> nomePorta(inteiro(local), ifNome, ifDescr, "porta " + local));
            String remota = Optional.ofNullable(vazio(remPortaDescr.get(indice))).orElse(vazio(remPortaId.get(indice)));
            vizinhos.add(new Vizinho(porta, nome.strip(), remota));
        });
        vizinhos.sort(Comparator.comparing(Vizinho::porta));
        return new Resultado(macs, vizinhos);
    }

    private static String nomePorta(Integer ifIndex, Map<String, String> ifNome, Map<String, String> ifDescr, String padrao) {
        if (ifIndex == null) {
            return padrao;
        }
        String k = String.valueOf(ifIndex);
        return Optional.ofNullable(vazio(ifNome.get(k))).or(() -> Optional.ofNullable(vazio(ifDescr == null ? null : ifDescr.get(k))))
                .orElse(padrao);
    }

    /** Seis números decimais do índice → AA:BB:CC:DD:EE:FF; multicast, zerado ou inválido → null */
    static String mac(String[] p) {
        if (p.length != 6) {
            return null;
        }
        StringBuilder b = new StringBuilder(17);
        int primeiro = -1;
        boolean zerado = true;
        for (String x : p) {
            Integer n = inteiro(x);
            if (n == null || n < 0 || n > 255) {
                return null;
            }
            if (primeiro < 0) {
                primeiro = n;
            }
            zerado &= n == 0;
            if (!b.isEmpty()) {
                b.append(':');
            }
            b.append(String.format("%02X", n));
        }
        return zerado || (primeiro & 1) == 1 ? null : b.toString();
    }

    private static Integer inteiro(String s) {
        try {
            return s == null ? null : Integer.valueOf(s.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

}
