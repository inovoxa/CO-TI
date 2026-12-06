package cn.iocoder.yudao.module.inventario.dominio;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Quem depende de quem na rede, a partir do que o SNMP leu das portas dos switches (tabela de MACs e vizinhos LLDP).
 * Só regras: o serviço carrega as portas e os ativos e grava as ligações.
 *
 * <p>Uma ligação vai de cima para baixo: {@code origem} é o equipamento que, se parar, deixa o {@code destino} sem rede.
 *
 * <ul>
 *   <li><b>Switch acima de switch (LLDP):</b> a porta de subida de um switch é a que tem mais MACs (por ela passa o resto
 *   da rede). O vizinho LLDP nessa porta é quem está acima dele. Se os dois lados disserem que o outro está acima, vale o
 *   do switch cuja subida tem mais MACs: ele vê mais do resto da rede, então está mais na ponta.</li>
 *   <li><b>Vizinho LLDP numa porta comum</b> (AP, telefone, switch sem leitura própria): fica abaixo do switch.</li>
 *   <li><b>Equipamento pela tabela de MACs:</b> a porta de verdade é a com menos MACs entre todos os switches que o veem,
 *   fora as portas de subida e as que levam a outro switch lido pelo SNMP. Porta com muitos MACs não serve: há um
 *   switch no meio que não responde SNMP.</li>
 * </ul>
 */
public final class Topologia {

    /** Porta com mais MACs que isto tem outro switch no meio: não serve como a porta de uma máquina */
    public static final int MAXIMO_MACS_PORTA_DE_ACESSO = 24;

    /** Uma linha de {@code cmdb.switch_porta} */
    public record Porta(long switchId, String porta, String tipo, String mac, String vizinho, String vizinhoPorta,
                        Integer macsNaPorta, LocalDateTime vistoEm) {
    }

    /** Ligação calculada. tipo: lldp | porta */
    public record Ligacao(long origemId, long destinoId, String tipo, String porta, LocalDateTime vistoEm) {
    }

    private Topologia() {
    }

    /**
     * @param portas  tudo o que está em cmdb.switch_porta
     * @param porMac  MAC (maiúsculo, com dois-pontos) → ativo
     * @param porNome nome normalizado ({@link #normalizarNome}) → ativo, para achar o vizinho LLDP
     */
    public static List<Ligacao> calcular(List<Porta> portas, Map<String, Long> porMac, Map<String, Long> porNome) {
        Map<Long, List<Porta>> porSwitch = new LinkedHashMap<>();
        for (Porta p : portas) {
            porSwitch.computeIfAbsent(p.switchId(), k -> new ArrayList<>()).add(p);
        }
        Set<Long> switches = porSwitch.keySet();

        // ---- porta de subida de cada switch: a com mais MACs (sem empate)
        Map<Long, String> subida = new HashMap<>();
        Map<Long, Integer> macsNaSubida = new HashMap<>();
        subidas(porSwitch, subida, macsNaSubida);

        // ---- LLDP
        Map<Long, Ligacao> paiDoSwitch = new HashMap<>();          // switch → ligação de quem está acima
        List<Ligacao> lldpAbaixo = new ArrayList<>();               // vizinho em porta comum
        Map<Long, Set<String>> portasParaSwitch = new HashMap<>();  // portas que levam a outro switch lido
        porSwitch.forEach((sw, lista) -> {
            for (Porta p : lista) {
                if (!"lldp".equals(p.tipo())) {
                    continue;
                }
                Long viz = porNome.get(normalizarNome(p.vizinho()));
                if (viz == null || viz == sw) {
                    continue;
                }
                if (switches.contains(viz)) {
                    portasParaSwitch.computeIfAbsent(sw, k -> new HashSet<>()).add(p.porta());
                }
                if (!subida.containsKey(sw)) {
                    // sem saber a subida, não dá para dizer se o vizinho está acima ou abaixo
                    continue;
                }
                if (p.porta() != null && p.porta().equals(subida.get(sw))) {
                    paiDoSwitch.put(sw, new Ligacao(viz, sw, "lldp", p.vizinhoPorta(), p.vistoEm()));
                } else {
                    lldpAbaixo.add(new Ligacao(sw, viz, "lldp", p.porta(), p.vistoEm()));
                }
            }
        });
        // os dois lados dizem que o outro está acima: fica abaixo quem tem mais MACs na subida
        for (Long sw : new ArrayList<>(paiDoSwitch.keySet())) {
            Ligacao l = paiDoSwitch.get(sw);
            if (l == null) {
                continue;
            }
            Ligacao volta = paiDoSwitch.get(l.origemId());
            if (volta != null && volta.origemId() == sw) {
                int eu = macsNaSubida.getOrDefault(sw, 0);
                int ele = macsNaSubida.getOrDefault(l.origemId(), 0);
                if (eu >= ele) {
                    paiDoSwitch.remove(l.origemId());
                } else {
                    paiDoSwitch.remove(sw);
                }
            }
        }
        Map<String, Ligacao> resultado = new LinkedHashMap<>();
        paiDoSwitch.values().forEach(l -> guardar(resultado, l));
        for (Ligacao l : lldpAbaixo) {
            // um switch lido que já achou quem está acima dele não fica abaixo de outro
            if (paiDoSwitch.containsKey(l.destinoId())) {
                continue;
            }
            // nem fica abaixo de quem está abaixo dele
            Ligacao doOutro = paiDoSwitch.get(l.origemId());
            if (doOutro != null && doOutro.origemId() == l.destinoId()) {
                continue;
            }
            guardar(resultado, l);
        }
        Set<Long> comPai = new HashSet<>();
        resultado.values().forEach(l -> comPai.add(l.destinoId()));

        // ---- tabela de MACs: a porta com menos MACs de cada equipamento
        Map<Long, Porta> melhor = new HashMap<>();
        porSwitch.forEach((sw, lista) -> {
            for (Porta p : lista) {
                if (!"mac".equals(p.tipo()) || p.mac() == null || p.porta() == null) {
                    continue;
                }
                int n = p.macsNaPorta() == null ? Integer.MAX_VALUE : p.macsNaPorta();
                if (n > MAXIMO_MACS_PORTA_DE_ACESSO || p.porta().equals(subida.get(sw))
                        || portasParaSwitch.getOrDefault(sw, Set.of()).contains(p.porta())) {
                    continue;
                }
                Long ativo = porMac.get(p.mac().toUpperCase(Locale.ROOT));
                if (ativo == null || ativo == sw || comPai.contains(ativo)) {
                    continue;
                }
                Porta atual = melhor.get(ativo);
                if (atual == null || n < atual.macsNaPorta()
                        || (n == atual.macsNaPorta() && depois(p.vistoEm(), atual.vistoEm()))) {
                    melhor.put(ativo, p);
                }
            }
        });
        melhor.forEach((ativo, p) -> guardar(resultado, new Ligacao(p.switchId(), ativo, "porta", p.porta(), p.vistoEm())));
        return new ArrayList<>(resultado.values());
    }

    /** MAC numa porta de acesso que não é de nenhum ativo cadastrado */
    public record Desconhecido(long switchId, String porta, String mac, LocalDateTime vistoEm) {
    }

    /**
     * Equipamentos que aparecem numa porta de acesso (até {@link #MAXIMO_MACS_PORTA_DE_ACESSO} MACs, fora a subida e
     * as portas com vizinho LLDP, como um AP com os celulares do Wi-Fi atrás) e não estão no inventário.
     *
     * @param switches só estes switches; null = todos
     */
    public static List<Desconhecido> desconhecidos(List<Porta> portas, Map<String, Long> porMac, Set<Long> switches) {
        Map<Long, List<Porta>> porSwitch = new LinkedHashMap<>();
        for (Porta p : portas) {
            if (switches == null || switches.contains(p.switchId())) {
                porSwitch.computeIfAbsent(p.switchId(), k -> new ArrayList<>()).add(p);
            }
        }
        Map<Long, String> subida = new HashMap<>();
        subidas(porSwitch, subida, new HashMap<>());
        List<Desconhecido> res = new ArrayList<>();
        porSwitch.forEach((sw, lista) -> {
            Set<String> comVizinho = new HashSet<>();
            for (Porta p : lista) {
                if ("lldp".equals(p.tipo()) && p.porta() != null) {
                    comVizinho.add(p.porta());
                }
            }
            Set<String> vistos = new HashSet<>();
            for (Porta p : lista) {
                if (!"mac".equals(p.tipo()) || p.mac() == null || p.porta() == null || p.macsNaPorta() == null
                        || p.macsNaPorta() > MAXIMO_MACS_PORTA_DE_ACESSO || p.porta().equals(subida.get(sw))
                        || comVizinho.contains(p.porta())) {
                    continue;
                }
                String mac = p.mac().toUpperCase(Locale.ROOT);
                if (!porMac.containsKey(mac) && vistos.add(mac)) {
                    res.add(new Desconhecido(sw, p.porta(), mac, p.vistoEm()));
                }
            }
        });
        return res;
    }

    /** MAC administrado localmente (aleatório): celular ou notebook no Wi-Fi, máquina virtual */
    public static boolean macAleatorio(String mac) {
        if (mac == null || mac.length() < 2) {
            return false;
        }
        int segundo = Character.digit(mac.charAt(1), 16);
        return segundo >= 0 && (segundo & 0x2) != 0;
    }

    /** Porta de subida de cada switch: a com mais MACs, sem empate e com pelo menos 2 */
    private static void subidas(Map<Long, List<Porta>> porSwitch, Map<Long, String> subida, Map<Long, Integer> macsNaSubida) {
        porSwitch.forEach((sw, lista) -> {
            Map<String, Integer> contagem = new HashMap<>();
            for (Porta p : lista) {
                if ("mac".equals(p.tipo()) && p.porta() != null) {
                    contagem.merge(p.porta(), 1, Integer::sum);
                }
            }
            String melhor = null;
            int max = 0;
            boolean empate = false;
            for (Map.Entry<String, Integer> e : contagem.entrySet()) {
                if (e.getValue() > max) {
                    melhor = e.getKey();
                    max = e.getValue();
                    empate = false;
                } else if (e.getValue() == max) {
                    empate = true;
                }
            }
            if (melhor != null && !empate && max >= 2) {
                subida.put(sw, melhor);
                macsNaSubida.put(sw, max);
            }
        });
    }

    /**
     * Nome para comparar o vizinho LLDP com o cadastro: minúsculo e sem o domínio ("SW-CORE.pref.local" → "sw-core").
     */
    public static String normalizarNome(String nome) {
        if (nome == null) {
            return null;
        }
        String n = nome.trim().toLowerCase(Locale.ROOT);
        // IP não tem domínio para tirar
        if (!n.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            int ponto = n.indexOf('.');
            if (ponto > 0) {
                n = n.substring(0, ponto);
            }
        }
        return n.isEmpty() ? null : n;
    }

    /** A primeira vale: nunca guarda A → B e B → A juntos (o serviço apaga o contrário de cada ligação nova) */
    private static void guardar(Map<String, Ligacao> m, Ligacao l) {
        if (!m.containsKey(l.destinoId() + ">" + l.origemId())) {
            m.putIfAbsent(l.origemId() + ">" + l.destinoId(), l);
        }
    }

    private static boolean depois(LocalDateTime a, LocalDateTime b) {
        return a != null && (b == null || a.isAfter(b));
    }

}
