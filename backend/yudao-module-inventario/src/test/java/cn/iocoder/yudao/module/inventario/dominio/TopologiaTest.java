package cn.iocoder.yudao.module.inventario.dominio;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TopologiaTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 6, 10, 0);
    private static final long CORE = 1, ANDAR = 2, PC = 10, IMP = 11, AP = 12, PC2 = 13;

    private static Topologia.Porta mac(long sw, String porta, String mac, int naPorta) {
        return new Topologia.Porta(sw, porta, "mac", mac, null, null, naPorta, AGORA);
    }

    private static Topologia.Porta lldp(long sw, String porta, String vizinho, String portaRemota) {
        return new Topologia.Porta(sw, porta, "lldp", null, vizinho, portaRemota, null, AGORA);
    }

    /** n MACs de enchimento numa porta (o resto da rede) */
    private static void encher(List<Topologia.Porta> l, long sw, String porta, int n, int base) {
        for (int i = 0; i < n; i++) {
            l.add(mac(sw, porta, String.format("02:00:00:00:%02X:%02X", base, i), n));
        }
    }

    private static Optional<Topologia.Ligacao> acima(List<Topologia.Ligacao> r, long destino) {
        return r.stream().filter(l -> l.destinoId() == destino).findFirst();
    }

    private static final Map<String, Long> NOMES = Map.of("sw-core", CORE, "sw-andar2", ANDAR, "ap-sala", AP);

    @Test
    void switchDaPontaFicaAbaixoDoCentralPelaSubida() {
        List<Topologia.Porta> p = new ArrayList<>();
        // o andar: subida Gi0/1 com 40 MACs (o resto da rede), o PC na Gi0/3 e a impressora na Gi0/7
        encher(p, ANDAR, "Gi0/1", 40, 1);
        p.add(mac(ANDAR, "Gi0/3", "AA:00:00:00:00:10", 1));
        p.add(mac(ANDAR, "Gi0/7", "AA:00:00:00:00:11", 1));
        p.add(lldp(ANDAR, "Gi0/1", "SW-CORE.pref.local", "Gi1/0/1"));
        // o central vê o andar na Gi1/0/1 (os 2 equipamentos dele) e a subida para o roteador com 60
        encher(p, CORE, "Gi1/0/48", 60, 2);
        p.add(mac(CORE, "Gi1/0/1", "AA:00:00:00:00:10", 2));
        p.add(mac(CORE, "Gi1/0/1", "AA:00:00:00:00:11", 2));
        p.add(lldp(CORE, "Gi1/0/1", "sw-andar2", "Gi0/1"));

        List<Topologia.Ligacao> r = Topologia.calcular(p, Map.of("AA:00:00:00:00:10", PC, "AA:00:00:00:00:11", IMP), NOMES);

        Topologia.Ligacao andar = acima(r, ANDAR).orElseThrow();
        assertEquals(CORE, andar.origemId());
        assertEquals("lldp", andar.tipo());
        assertEquals("Gi1/0/1", andar.porta());
        // as máquinas ficam no andar (porta com menos MACs), não no central
        assertEquals(ANDAR, acima(r, PC).orElseThrow().origemId());
        assertEquals("Gi0/3", acima(r, PC).orElseThrow().porta());
        assertEquals(ANDAR, acima(r, IMP).orElseThrow().origemId());
        assertEquals(3, r.size());
    }

    @Test
    void osDoisLadosDizendoQueOOutroEstaAcimaFicaAbaixoQuemVeMaisDaRede() {
        List<Topologia.Porta> p = new ArrayList<>();
        // o central tem a maior porta voltada para o andar (sem roteador visível): os dois apontam um para o outro
        encher(p, CORE, "Gi1/0/1", 10, 1);
        p.add(lldp(CORE, "Gi1/0/1", "sw-andar2", "Gi0/1"));
        encher(p, ANDAR, "Gi0/1", 30, 2);
        p.add(lldp(ANDAR, "Gi0/1", "sw-core", "Gi1/0/1"));

        List<Topologia.Ligacao> r = Topologia.calcular(p, Map.of(), NOMES);

        assertEquals(1, r.size());
        assertEquals(CORE, r.get(0).origemId());
        assertEquals(ANDAR, r.get(0).destinoId());
    }

    @Test
    void vizinhoLldpEmPortaComumFicaAbaixo() {
        List<Topologia.Porta> p = new ArrayList<>();
        encher(p, CORE, "Gi1/0/48", 30, 1);
        p.add(lldp(CORE, "Gi1/0/24", "AP-SALA", "eth0"));

        List<Topologia.Ligacao> r = Topologia.calcular(p, Map.of(), NOMES);

        Topologia.Ligacao ap = acima(r, AP).orElseThrow();
        assertEquals(CORE, ap.origemId());
        assertEquals("Gi1/0/24", ap.porta());
    }

    @Test
    void portaComMuitosMacsNaoServe() {
        List<Topologia.Porta> p = new ArrayList<>();
        encher(p, CORE, "Gi1/0/48", 60, 1);
        // a máquina só aparece numa porta com 30 MACs: há um switch sem SNMP no meio
        encher(p, CORE, "Gi1/0/5", 29, 2);
        p.add(mac(CORE, "Gi1/0/5", "AA:00:00:00:00:10", 30));

        List<Topologia.Ligacao> r = Topologia.calcular(p, Map.of("AA:00:00:00:00:10", PC), NOMES);

        assertTrue(acima(r, PC).isEmpty());
    }

    @Test
    void semDadosParaSaberASubidaNaoInventaPai() {
        // um switch só com um MAC: não dá para dizer qual porta é a de subida
        List<Topologia.Porta> p = List.of(mac(ANDAR, "Gi0/3", "AA:00:00:00:00:10", 1),
                lldp(ANDAR, "Gi0/1", "sw-core", "Gi1/0/1"));

        List<Topologia.Ligacao> r = Topologia.calcular(p, Map.of("AA:00:00:00:00:10", PC), NOMES);

        // o vizinho fica sem ligação (não se sabe o lado); o PC fica no andar
        assertEquals(ANDAR, acima(r, PC).orElseThrow().origemId());
        assertTrue(acima(r, CORE).isEmpty());
        assertTrue(acima(r, ANDAR).isEmpty());
    }

    @Test
    void empateDePortaFicaComALeituraMaisRecente() {
        List<Topologia.Porta> p = new ArrayList<>();
        encher(p, CORE, "Gi1/0/48", 30, 1);
        encher(p, ANDAR, "Gi0/1", 30, 2);
        p.add(new Topologia.Porta(CORE, "Gi1/0/9", "mac", "AA:00:00:00:00:13", null, null, 1, AGORA.minusHours(2)));
        p.add(new Topologia.Porta(ANDAR, "Gi0/9", "mac", "aa:00:00:00:00:13", null, null, 1, AGORA));

        List<Topologia.Ligacao> r = Topologia.calcular(p, Map.of("AA:00:00:00:00:13", PC2), NOMES);

        assertEquals(ANDAR, acima(r, PC2).orElseThrow().origemId());
    }

    @Test
    void normalizaNome() {
        assertEquals("sw-core", Topologia.normalizarNome(" SW-CORE.prefeitura.local "));
        assertEquals("10.0.0.1", Topologia.normalizarNome("10.0.0.1"));
        assertNull(Topologia.normalizarNome(null));
        assertNull(Topologia.normalizarNome("  "));
    }

    @Test
    void desconhecidosSoNasPortasDeAcesso() {
        List<Topologia.Porta> p = new ArrayList<>();
        encher(p, ANDAR, "Gi0/1", 40, 1);                                   // subida: fora
        p.add(mac(ANDAR, "Gi0/3", "AA:00:00:00:00:10", 1));                 // cadastrado: fora
        p.add(mac(ANDAR, "Gi0/4", "b8:27:eb:00:00:01", 1));                 // desconhecido
        p.add(mac(ANDAR, "Gi0/24", "AA:00:00:00:00:99", 3));                // atrás do AP (porta com vizinho LLDP): fora
        p.add(lldp(ANDAR, "Gi0/24", "AP-SALA", "eth0"));
        encher(p, ANDAR, "Gi0/9", 30, 2);                                   // porta com switch sem SNMP: fora
        p.add(mac(CORE, "Gi1/0/5", "AA:00:00:00:00:77", 1));                // outro switch: fora do filtro

        List<Topologia.Desconhecido> d = Topologia.desconhecidos(p, Map.of("AA:00:00:00:00:10", PC), Set.of(ANDAR));

        assertEquals(1, d.size());
        assertEquals("B8:27:EB:00:00:01", d.get(0).mac());
        assertEquals("Gi0/4", d.get(0).porta());
        assertEquals(ANDAR, d.get(0).switchId());
    }

    @Test
    void macAleatorio() {
        assertTrue(Topologia.macAleatorio("DA:A1:19:00:00:01"));
        assertTrue(Topologia.macAleatorio("02:00:00:00:00:01"));
        assertFalse(Topologia.macAleatorio("B8:27:EB:00:00:01"));
        assertFalse(Topologia.macAleatorio(null));
    }

}
