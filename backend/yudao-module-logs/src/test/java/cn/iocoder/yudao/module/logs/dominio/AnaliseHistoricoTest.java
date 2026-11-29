package cn.iocoder.yudao.module.logs.dominio;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnaliseHistoricoTest {

    /** Visita normal: começo e fim da cadeia de redirecionamento ao mesmo tempo */
    private static final int LINK = 0x30000000;
    private static final List<String> INSTITUCIONAIS = List.of("gov.br", "1doc.com.br");

    private static AnaliseHistorico.Visita v(String quando, String url, String titulo) {
        return new AnaliseHistorico.Visita(LocalDateTime.parse(quando), url, titulo, LINK, null);
    }

    @Test
    void classificaPeloDominioEPeloCaminhoDoGoogle() {
        assertEquals(CategoriaSite.INSTITUCIONAL, CategoriaSite.de("https://araraquara.1doc.com.br/b.php", null, INSTITUCIONAIS));
        assertEquals(CategoriaSite.INSTITUCIONAL, CategoriaSite.de("http://sistema3.araraquara.sp.gov.br:8080/x", null, INSTITUCIONAIS));
        // "1doc.com.br" não pega um domínio que só termina com as mesmas letras
        assertEquals(CategoriaSite.OUTROS, CategoriaSite.de("https://meu1doc.com.br/", null, INSTITUCIONAIS));
        assertEquals(CategoriaSite.MAPAS, CategoriaSite.de("https://www.google.com/maps/place/Vivi+Caf%C3%A9/@-21.7,-48.1,17z", null, INSTITUCIONAIS));
        assertEquals(CategoriaSite.PESQUISAS, CategoriaSite.de("https://www.google.com/search?q=uol", null, INSTITUCIONAIS));
        assertEquals(CategoriaSite.PESQUISAS, CategoriaSite.de("https://www.bing.com/search?q=x", "x", INSTITUCIONAIS));
        // o Chrome guarda também o que se digita na busca do Maps e do YouTube: isso é uso deles, não pesquisa
        assertEquals(CategoriaSite.MAPAS, CategoriaSite.de("https://www.google.com/maps/search/Hot%C3%A9is/@-26.8,-49.2,43m",
                "Hotéis/@-26.8,-49.2,43m", INSTITUCIONAIS));
        assertEquals(CategoriaSite.VIDEOS, CategoriaSite.de("https://www.youtube.com/results?search_query=reforma",
                "reforma", INSTITUCIONAIS));
        assertEquals(CategoriaSite.VIDEOS, CategoriaSite.de("https://globoplay.globo.com/v/1", null, INSTITUCIONAIS));
        assertEquals(CategoriaSite.NOTICIAS, CategoriaSite.de("https://noticias.uol.com.br/a", null, INSTITUCIONAIS));
        assertEquals(CategoriaSite.COMUNICACAO, CategoriaSite.de("https://teams.live.com/v2/", null, INSTITUCIONAIS));
        assertEquals("sistema3.araraquara.sp.gov.br:8080", CategoriaSite.dominio("http://sistema3.araraquara.sp.gov.br:8080/x"));
        assertEquals("uol.com.br", CategoriaSite.dominio("https://www.uol.com.br/"));
        assertEquals("(página do navegador)", CategoriaSite.dominio("chrome://newtab/"));
        assertEquals("(arquivo local)", CategoriaSite.dominio("file:///C:/x.pdf"));
    }

    @Test
    void tempoPeloIntervaloLimitadoEDescartaRedirecionamentoEForaDoPeriodo() {
        List<AnaliseHistorico.Visita> vs = new ArrayList<>(List.of(
                v("2026-11-24T08:00:00", "https://araraquara.1doc.com.br/a", "1Doc"),
                // etapa intermediária de redirecionamento: não conta
                new AnaliseHistorico.Visita(LocalDateTime.parse("2026-11-24T08:00:30"), "https://t.co/x", null, 0x10000000, null),
                v("2026-11-24T08:02:00", "https://www.uol.com.br/", "UOL"),
                // 3 horas depois: o intervalo para no limite de 5 minutos
                v("2026-11-24T11:02:00", "https://www.youtube.com/watch?v=abcdefghijk", "(3) Vídeo um - YouTube"),
                v("2026-11-24T11:03:00", "https://www.youtube.com/watch?v=abcdefghijk&t=10", "Vídeo um - YouTube"),
                v("2026-11-29T20:00:00", "https://www.uol.com.br/", "UOL"),
                v("2026-12-02T09:00:00", "https://www.uol.com.br/", "UOL")));

        AnaliseHistorico.Resultado r = AnaliseHistorico.analisar(vs, List.of(), LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 30), INSTITUCIONAIS, 10);

        assertEquals(7, r.noArquivo());
        assertEquals(1, r.redirecionamentos());
        assertEquals(1, r.foraDoPeriodo());
        assertEquals(5, r.consideradas());
        // 2 min (1Doc) + 5 min (UOL, limitado) + 1 min + 5 min (YouTube) + 0 (última)
        assertEquals((2 + 5 + 1 + 5) * 60, r.segundos());
        assertEquals(2 * 60, r.categorias().stream().filter(c -> c.categoria() == CategoriaSite.INSTITUCIONAL).findFirst().orElseThrow().segundos());
        assertEquals(2, r.dias());
        // domingo às 20h: fim de semana e fora do horário
        assertEquals(1, r.fimDeSemana());
        assertEquals(1, r.foraDoHorario());
        // o mesmo vídeo aberto duas vezes conta uma, com o título sem o "(3)" das notificações
        assertEquals(1, r.videosDistintos());
        assertEquals("Vídeo um", r.videos().get(0).titulo());
        assertEquals(LocalDate.of(2026, 11, 1), r.de());
    }

    @Test
    void pesquisasTemUmNumeroSoELocaisDoMapaVaoPeloTempo() {
        List<AnaliseHistorico.Visita> vs = List.of(
                new AnaliseHistorico.Visita(LocalDateTime.parse("2026-11-24T09:00:00"), "https://www.google.com/search?q=uol", "uol - Pesquisa Google", LINK, "uol"),
                new AnaliseHistorico.Visita(LocalDateTime.parse("2026-11-24T09:01:00"), "https://www.google.com/search?q=UOL", "UOL - Pesquisa Google", LINK, "UOL "),
                v("2026-11-24T09:02:00", "https://www.google.com/maps/place/Bar+Do+Jovem/@1,2", "Bar Do Jovem - Google Maps"),
                // muitos registros de um local em pouco tempo
                v("2026-11-24T09:02:05", "https://www.google.com/maps/place/Vivi+Caf%C3%A9/@1,2", "Google Maps"),
                v("2026-11-24T09:02:10", "https://www.google.com/maps/place/Vivi+Caf%C3%A9/@1,3", "Google Maps"),
                v("2026-11-24T09:02:15", "https://www.google.com/maps/place/Vivi+Caf%C3%A9/@1,4", "Google Maps"),
                v("2026-11-24T09:02:20", "https://www.google.com/maps/@1,5,17z", "Google Maps"),
                v("2026-11-24T09:10:00", "https://www.gov.br/", "gov.br"));

        AnaliseHistorico.Resultado r = AnaliseHistorico.analisar(vs, List.of(), null, null, INSTITUCIONAIS, 10);

        assertEquals(2, r.pesquisas());
        assertEquals(1, r.termos().size());
        assertEquals(2, r.termos().get(0).acessos());
        // o Bar teve 5 s e 1 registro; o Vivi Café, 15 s e 3 registros: pelo tempo, o Vivi Café vem antes
        assertEquals(List.of("Vivi Café", "Bar Do Jovem"), r.locais().stream().map(AnaliseHistorico.Contagem::nome).toList());
        // google.com fica com a categoria em que passou mais tempo
        assertEquals(CategoriaSite.MAPAS, r.sites().stream().filter(s -> s.dominio().equals("google.com")).findFirst().orElseThrow().categoria());
    }

}
