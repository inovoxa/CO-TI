package cn.iocoder.yudao.module.logs.dominio;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Números do relatório de acessos a partir das visitas do histórico do Chrome, já em horário local.
 *
 * <p>Ficam de fora as etapas intermediárias de redirecionamento (o Chrome grava cada salto como uma visita, mas a pessoa
 * só vê a página final) e as visitas fora do período pedido.
 *
 * <p>O tempo é estimado pelo intervalo entre uma visita e a seguinte, limitado a {@link #LIMITE}: o histórico não diz
 * quanto tempo a aba ficou em foco. A coluna de duração do próprio Chrome conta abas esquecidas abertas e infla o total.
 */
public final class AnaliseHistorico {

    public static final Duration LIMITE = Duration.ofMinutes(5);
    /** Antes das 7h ou a partir das 19h conta como fora do horário comercial */
    static final LocalTime INICIO_DIA = LocalTime.of(7, 0), FIM_DIA = LocalTime.of(19, 0);

    /** Bits de {@code visits.transition} do Chrome */
    static final int TIPO = 0xFF, SUBFRAME_AUTO = 3, SUBFRAME_MANUAL = 4, FIM_DA_CADEIA = 0x20000000;

    public record Visita(LocalDateTime momento, String url, String titulo, int transicao, String termo) {
    }

    public record Download(LocalDateTime momento, String arquivo, String site) {
    }

    public record Categoria(CategoriaSite categoria, long segundos, long acessos) {
    }

    public record Site(String dominio, CategoriaSite categoria, long segundos, long acessos) {
    }

    public record Contagem(String nome, long segundos, long acessos) {
    }

    public record Video(LocalDateTime momento, String titulo) {
    }

    public record Dia(LocalDate dia, long segundos) {
    }

    /** Um link aberto no período, como na lista "Sites acessados no período" do relatório */
    public record Link(LocalDateTime momento, String titulo, String url, String dominio) {
    }

    /** No máximo quantos links entram no relatório (os mais recentes); a lista completa sai no Exportar da tela */
    public static final int MAX_LINKS = 20_000;

    public record Resultado(
            long noArquivo, LocalDateTime primeiraNoArquivo, LocalDateTime ultimaNoArquivo,
            long redirecionamentos, long foraDoPeriodo, long consideradas,
            LocalDate de, LocalDate ate,
            long segundos, long dias, Map<CategoriaSite.Grupo, Long> porGrupo,
            List<Categoria> categorias, List<Site> sites, long sitesDistintos,
            long[] porHora, long[] porDiaSemana, Map<YearMonth, Long> porMes, List<Dia> diasMaisLongos,
            LocalTime primeiroHorario, LocalTime ultimoHorario, long fimDeSemana, long foraDoHorario,
            long pesquisas, List<Contagem> termos,
            List<Contagem> locais, long locaisDistintos, List<Video> videos, long videosDistintos,
            List<Download> downloads, List<Link> links) {

        public long mediaDiaria() {
            return dias == 0 ? 0 : segundos / dias;
        }

        /** Percentual (0 a 100) do tempo no grupo */
        public double percentual(CategoriaSite.Grupo g) {
            return segundos == 0 ? 0 : 100.0 * porGrupo.getOrDefault(g, 0L) / segundos;
        }
    }

    /**
     * Uma visita como a tela mostra: com domínio, categoria e o tempo estimado até a próxima. As etapas de
     * redirecionamento vêm marcadas e com tempo zero.
     */
    public record VisitaAnalisada(LocalDateTime momento, String titulo, String url, String dominio,
                                  CategoriaSite categoria, long segundos, boolean redirecionamento) {
    }

    /** Todas as visitas do arquivo, da mais recente para a mais antiga, para consultar por dia, período e site */
    public static List<VisitaAnalisada> detalhar(List<Visita> todas, Collection<String> institucionais) {
        List<Visita> ordenadas = new ArrayList<>(todas);
        ordenadas.sort(Comparator.comparing(Visita::momento));
        List<Integer> contadas = new ArrayList<>();
        for (int i = 0; i < ordenadas.size(); i++) {
            if (!redirecionamento(ordenadas.get(i))) {
                contadas.add(i);
            }
        }
        long[] segundos = new long[ordenadas.size()];
        for (int k = 0; k + 1 < contadas.size(); k++) {
            segundos[contadas.get(k)] = Math.min(Duration.between(ordenadas.get(contadas.get(k)).momento(),
                    ordenadas.get(contadas.get(k + 1)).momento()).getSeconds(), LIMITE.getSeconds());
        }
        List<VisitaAnalisada> out = new ArrayList<>(ordenadas.size());
        for (int i = ordenadas.size() - 1; i >= 0; i--) {
            Visita v = ordenadas.get(i);
            out.add(new VisitaAnalisada(v.momento(), v.titulo(), v.url(), CategoriaSite.dominio(v.url()),
                    CategoriaSite.de(v.url(), v.termo(), institucionais), segundos[i], redirecionamento(v)));
        }
        return out;
    }

    static boolean redirecionamento(Visita v) {
        int tipo = v.transicao() & TIPO;
        return tipo == SUBFRAME_AUTO || tipo == SUBFRAME_MANUAL || (v.transicao() & FIM_DA_CADEIA) == 0;
    }

    private static final Pattern PLACE = Pattern.compile("^/maps/(?:place|search)/([^/@]+)");
    private static final Pattern SHORTS = Pattern.compile("^/shorts/([A-Za-z0-9_-]{6,})");
    private static final Pattern PARAM_V = Pattern.compile("(?:^|&)v=([A-Za-z0-9_-]{6,})");

    private AnaliseHistorico() {
    }

    /**
     * @param de             primeiro dia (inclusive); nulo = desde a primeira visita do arquivo
     * @param ate            último dia (inclusive); nulo = até a última
     * @param institucionais domínios-base dos sistemas do órgão
     * @param maxLista       quantos itens entram nas listas (sites, termos, locais, vídeos)
     */
    public static Resultado analisar(List<Visita> todas, List<Download> downloadsDoArquivo, LocalDate de, LocalDate ate,
                                     Collection<String> institucionais, int maxLista) {
        List<Visita> ordenadas = new ArrayList<>(todas);
        ordenadas.sort(Comparator.comparing(Visita::momento));
        LocalDateTime primeira = ordenadas.isEmpty() ? null : ordenadas.get(0).momento();
        LocalDateTime ultima = ordenadas.isEmpty() ? null : ordenadas.get(ordenadas.size() - 1).momento();

        long redirecionamentos = 0, fora = 0;
        List<Visita> visitas = new ArrayList<>();
        for (Visita v : ordenadas) {
            if (redirecionamento(v)) {
                redirecionamentos++;
            } else if ((de != null && v.momento().toLocalDate().isBefore(de)) || (ate != null && v.momento().toLocalDate().isAfter(ate))) {
                fora++;
            } else {
                visitas.add(v);
            }
        }

        Map<CategoriaSite, long[]> porCategoria = new EnumMap<>(CategoriaSite.class);
        Map<String, long[]> porSite = new HashMap<>();
        // google.com tem mapas e pesquisas: o domínio fica com a categoria em que passou mais tempo
        Map<String, Map<CategoriaSite, Long>> categoriasDoSite = new HashMap<>();
        Map<CategoriaSite.Grupo, Long> porGrupo = new EnumMap<>(CategoriaSite.Grupo.class);
        long[] porHora = new long[24];
        long[] porDiaSemana = new long[7];
        Map<YearMonth, Long> porMes = new TreeMap<>();
        Map<LocalDate, Long> porDia = new TreeMap<>();
        Map<String, long[]> termos = new HashMap<>();
        Map<String, String> grafiaTermo = new HashMap<>();
        Map<String, long[]> locais = new HashMap<>();
        Map<String, String> grafiaLocal = new HashMap<>();
        Map<String, Video> videos = new LinkedHashMap<>();
        long total = 0, fimDeSemana = 0, foraDoHorario = 0, pesquisas = 0;
        LocalTime primeiroHorario = null, ultimoHorario = null;

        for (int i = 0; i < visitas.size(); i++) {
            Visita v = visitas.get(i);
            long seg = i + 1 < visitas.size()
                    ? Math.min(Duration.between(v.momento(), visitas.get(i + 1).momento()).getSeconds(), LIMITE.getSeconds()) : 0;
            CategoriaSite cat = CategoriaSite.de(v.url(), v.termo(), institucionais);
            String dominio = CategoriaSite.dominio(v.url());
            somar(porCategoria.computeIfAbsent(cat, k -> new long[2]), seg);
            somar(porSite.computeIfAbsent(dominio, k -> new long[2]), seg);
            categoriasDoSite.computeIfAbsent(dominio, k -> new EnumMap<>(CategoriaSite.class)).merge(cat, seg + 1, Long::sum);
            porGrupo.merge(cat.grupo(), seg, Long::sum);
            porHora[v.momento().getHour()] += seg;
            porDiaSemana[v.momento().getDayOfWeek().getValue() - 1] += seg;
            porMes.merge(YearMonth.from(v.momento()), seg, Long::sum);
            porDia.merge(v.momento().toLocalDate(), seg, Long::sum);
            total += seg;

            LocalTime hora = v.momento().toLocalTime();
            primeiroHorario = primeiroHorario == null || hora.isBefore(primeiroHorario) ? hora : primeiroHorario;
            ultimoHorario = ultimoHorario == null || hora.isAfter(ultimoHorario) ? hora : ultimoHorario;
            DayOfWeek d = v.momento().getDayOfWeek();
            if (d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY) {
                fimDeSemana++;
            }
            if (hora.isBefore(INICIO_DIA) || !hora.isBefore(FIM_DIA)) {
                foraDoHorario++;
            }

            if (cat == CategoriaSite.PESQUISAS) {
                pesquisas++;
                String termo = v.termo() == null ? null : v.termo().strip().replaceAll("\\s+", " ");
                if (termo != null && !termo.isEmpty()) {
                    String chave = termo.toLowerCase(Locale.ROOT);
                    grafiaTermo.putIfAbsent(chave, termo);
                    somar(termos.computeIfAbsent(chave, k -> new long[2]), seg);
                }
            } else if (cat == CategoriaSite.MAPAS) {
                String local = local(v);
                if (local != null) {
                    String chave = local.toLowerCase(Locale.ROOT);
                    grafiaLocal.putIfAbsent(chave, local);
                    somar(locais.computeIfAbsent(chave, k -> new long[2]), seg);
                }
            }
            String video = video(v.url());
            if (video != null) {
                String titulo = tituloVideo(v.titulo());
                if (titulo != null) {
                    // fica a última vez que o vídeo foi aberto
                    videos.remove(video);
                    videos.put(video, new Video(v.momento(), titulo));
                }
            }
        }
        Map<String, CategoriaSite> categoriaDoSite = new HashMap<>();
        categoriasDoSite.forEach((dom, m) -> categoriaDoSite.put(dom,
                m.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey()));

        List<Categoria> categorias = porCategoria.entrySet().stream()
                .map(e -> new Categoria(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingLong(Categoria::segundos).reversed().thenComparing(c -> -c.acessos())).toList();
        List<Site> sites = porSite.entrySet().stream()
                .map(e -> new Site(e.getKey(), categoriaDoSite.get(e.getKey()), e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingLong(Site::segundos).reversed().thenComparing(s -> -s.acessos())).limit(maxLista).toList();
        List<Dia> diasMaisLongos = porDia.entrySet().stream().map(e -> new Dia(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Dia::segundos).reversed()).limit(5).toList();
        List<Video> ultimosVideos = new ArrayList<>(videos.values());
        ultimosVideos.sort(Comparator.comparing(Video::momento).reversed());

        List<Download> downloads = downloadsDoArquivo.stream()
                .filter(x -> (de == null || !x.momento().toLocalDate().isBefore(de)) && (ate == null || !x.momento().toLocalDate().isAfter(ate)))
                .sorted(Comparator.comparing(Download::momento)).toList();

        LocalDate inicio = de != null ? de : visitas.isEmpty() ? null : visitas.get(0).momento().toLocalDate();
        LocalDate fim = ate != null ? ate : visitas.isEmpty() ? null : visitas.get(visitas.size() - 1).momento().toLocalDate();
        return new Resultado(todas.size(), primeira, ultima, redirecionamentos, fora, visitas.size(), inicio, fim,
                total, porDia.size(), porGrupo, categorias, sites, porSite.size(),
                porHora, porDiaSemana, porMes, diasMaisLongos, primeiroHorario, ultimoHorario, fimDeSemana, foraDoHorario,
                pesquisas, ranking(termos, grafiaTermo, maxLista, false),
                ranking(locais, grafiaLocal, maxLista, true), locais.size(),
                ultimosVideos.stream().limit(maxLista).toList(), videos.size(), downloads,
                links(visitas));
    }

    /** Do mais recente para o mais antigo, como a consulta da tela */
    private static List<Link> links(List<Visita> visitas) {
        List<Link> out = new ArrayList<>(Math.min(visitas.size(), MAX_LINKS));
        for (int i = visitas.size() - 1; i >= 0 && out.size() < MAX_LINKS; i--) {
            Visita v = visitas.get(i);
            out.add(new Link(v.momento(), v.titulo(), v.url(), CategoriaSite.dominio(v.url())));
        }
        return out;
    }

    private static void somar(long[] acc, long seg) {
        acc[0] += seg;
        acc[1]++;
    }

    /** Termos pela quantidade de vezes; locais pelo tempo (o Maps grava uma visita a cada movimento do mapa) */
    private static List<Contagem> ranking(Map<String, long[]> m, Map<String, String> grafia, int max, boolean porTempo) {
        Comparator<Contagem> ordem = porTempo
                ? Comparator.comparingLong(Contagem::segundos).reversed().thenComparing(c -> -c.acessos())
                : Comparator.comparingLong(Contagem::acessos).reversed().thenComparing(c -> -c.segundos());
        return m.entrySet().stream().map(e -> new Contagem(grafia.get(e.getKey()), e.getValue()[0], e.getValue()[1]))
                .sorted(ordem).limit(max).toList();
    }

    /** Lugar aberto no Maps: o nome no caminho (/maps/place/Nome/...) ou, sem ele, o título da página */
    static String local(Visita v) {
        try {
            URI u = URI.create(v.url());
            Matcher m = PLACE.matcher(u.getRawPath() == null ? "" : u.getRawPath());
            if (m.find()) {
                String nome = URLDecoder.decode(m.group(1), StandardCharsets.UTF_8).strip();
                if (!nome.isEmpty()) {
                    return nome;
                }
            }
        } catch (IllegalArgumentException e) {
            // endereço que não é URI válido: tenta pelo título
        }
        String t = v.titulo() == null ? "" : v.titulo().replaceFirst("\\s*[-–]\\s*Google Maps\\s*$", "").strip();
        return t.isEmpty() || t.equalsIgnoreCase("Google Maps") ? null : t;
    }

    /** Identificador do vídeo do YouTube (watch?v= ou /shorts/), ou nulo */
    static String video(String url) {
        try {
            URI u = URI.create(url);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            if (!(host.equals("youtube.com") || host.endsWith(".youtube.com"))) {
                return null;
            }
            String caminho = u.getRawPath() == null ? "" : u.getRawPath();
            Matcher s = SHORTS.matcher(caminho);
            if (s.find()) {
                return s.group(1);
            }
            if (caminho.equals("/watch") && u.getRawQuery() != null) {
                Matcher v = PARAM_V.matcher(u.getRawQuery());
                return v.find() ? v.group(1) : null;
            }
        } catch (IllegalArgumentException e) {
            return null;
        }
        return null;
    }

    private static String tituloVideo(String titulo) {
        if (titulo == null) {
            return null;
        }
        String t = titulo.replaceFirst("^\\(\\d+\\)\\s*", "").replaceFirst("\\s*-\\s*YouTube\\s*$", "").strip();
        return t.isEmpty() || t.equalsIgnoreCase("YouTube") ? null : t;
    }

}
