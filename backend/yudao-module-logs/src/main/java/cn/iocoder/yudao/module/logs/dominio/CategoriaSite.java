package cn.iocoder.yudao.module.logs.dominio;

import java.net.URI;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Categoria de um endereço do histórico do navegador, pelo domínio (e, no Google, pelo caminho: Maps e busca ficam no
 * mesmo google.com). A categoria diz o tipo de site, não se o acesso teve finalidade de trabalho: isso o relatório deixa
 * claro.
 */
public enum CategoriaSite {

    INSTITUCIONAL("Sistemas institucionais", Grupo.TRABALHO),
    COMUNICACAO("E-mail e comunicação", Grupo.TRABALHO),
    ESCRITORIO("Documentos e escritório", Grupo.TRABALHO),
    NOTICIAS("Portais de notícias", Grupo.ALHEIO),
    VIDEOS("Vídeos e streaming", Grupo.ALHEIO),
    REDES("Redes sociais e mensagens", Grupo.ALHEIO),
    COMPRAS("Compras", Grupo.ALHEIO),
    MAPAS("Mapas", Grupo.INDEFINIDO),
    PESQUISAS("Pesquisas", Grupo.INDEFINIDO),
    OUTROS("Outros sites", Grupo.INDEFINIDO);

    /** Como a categoria entra nos percentuais do resumo */
    public enum Grupo {
        TRABALHO, ALHEIO, INDEFINIDO
    }

    private final String rotulo;
    private final Grupo grupo;

    CategoriaSite(String rotulo, Grupo grupo) {
        this.rotulo = rotulo;
        this.grupo = grupo;
    }

    public String rotulo() {
        return rotulo;
    }

    public Grupo grupo() {
        return grupo;
    }

    /** Domínios-base (o próprio e os subdomínios) de cada categoria; o institucional vem da tela, por órgão */
    private static final List<String> COMUNICACAO_D = List.of("teams.microsoft.com", "teams.live.com", "skype.com",
            "outlook.office.com", "outlook.office365.com", "outlook.live.com", "mail.google.com", "meet.google.com",
            "zoom.us", "webex.com", "chat.google.com", "calendar.google.com");
    private static final List<String> ESCRITORIO_D = List.of("office.com", "microsoft365.com", "sharepoint.com",
            "onedrive.live.com", "docs.google.com", "drive.google.com", "sheets.google.com", "slides.google.com",
            "forms.google.com", "canva.com", "ilovepdf.com", "smallpdf.com", "dropbox.com", "wetransfer.com");
    private static final List<String> NOTICIAS_D = List.of("uol.com.br", "g1.globo.com", "globo.com", "folha.uol.com.br",
            "estadao.com.br", "terra.com.br", "r7.com", "cnnbrasil.com.br", "metropoles.com", "ig.com.br", "msn.com",
            "band.uol.com.br", "sbtnews.sbt.com.br", "gazetadopovo.com.br", "correiobraziliense.com.br", "bbc.com",
            "oglobo.globo.com", "veja.abril.com.br", "exame.com", "infomoney.com.br", "ge.globo.com", "lance.com.br",
            "acidadeon.com", "rcia.com.br");
    private static final List<String> VIDEOS_D = List.of("youtube.com", "youtu.be", "netflix.com", "primevideo.com",
            "globoplay.globo.com", "twitch.tv", "disneyplus.com", "max.com", "hbomax.com", "spotify.com", "deezer.com",
            "kwai.com", "vimeo.com", "dailymotion.com", "pluto.tv", "starplus.com", "paramountplus.com");
    private static final List<String> REDES_D = List.of("facebook.com", "instagram.com", "x.com", "twitter.com",
            "tiktok.com", "linkedin.com", "web.whatsapp.com", "whatsapp.com", "web.telegram.org", "telegram.org",
            "pinterest.com", "reddit.com", "threads.net", "kwai.com", "messenger.com", "discord.com");
    private static final List<String> COMPRAS_D = List.of("mercadolivre.com.br", "amazon.com.br", "amazon.com",
            "shopee.com.br", "magazineluiza.com.br", "magalu.com", "americanas.com.br", "aliexpress.com", "olx.com.br",
            "casasbahia.com.br", "shein.com", "temu.com", "kabum.com.br", "netshoes.com.br", "submarino.com.br");

    /** google.com, google.com.br, google.de... */
    private static final Pattern GOOGLE = Pattern.compile("^(www\\.)?google\\.[a-z.]+$");
    private static final Pattern BUSCA = Pattern.compile("^(www\\.)?(bing\\.com|duckduckgo\\.com|search\\.yahoo\\.com)$");

    /**
     * @param termoBusca termo que o navegador ligou à página. Só faz a visita contar como pesquisa num buscador: o Chrome
     *                   também guarda o que se digita na busca do Maps e do YouTube, e isso é uso do Maps e do YouTube
     * @param institucionais domínios-base dos sistemas do órgão, como "gov.br" ou "1doc.com.br"
     */
    public static CategoriaSite de(String url, String termoBusca, Collection<String> institucionais) {
        URI u = uri(url);
        String host = u == null || u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        String caminho = u == null || u.getRawPath() == null ? "" : u.getRawPath();
        if (GOOGLE.matcher(host).matches()) {
            if (caminho.startsWith("/maps")) {
                return MAPAS;
            }
            if (caminho.startsWith("/search") || caminho.equals("/") || caminho.isEmpty()
                    || (termoBusca != null && !termoBusca.isBlank())) {
                return PESQUISAS;
            }
        }
        if (host.startsWith("maps.google.") || host.equals("maps.app.goo.gl") || host.equals("waze.com") || host.endsWith(".waze.com")) {
            return MAPAS;
        }
        if (BUSCA.matcher(host).matches()) {
            return PESQUISAS;
        }
        if (pertence(host, institucionais)) {
            return INSTITUCIONAL;
        }
        if (pertence(host, COMUNICACAO_D)) {
            return COMUNICACAO;
        }
        if (pertence(host, ESCRITORIO_D)) {
            return ESCRITORIO;
        }
        if (pertence(host, VIDEOS_D)) {
            return VIDEOS;
        }
        if (pertence(host, REDES_D)) {
            return REDES;
        }
        if (pertence(host, COMPRAS_D)) {
            return COMPRAS;
        }
        if (pertence(host, NOTICIAS_D)) {
            return NOTICIAS;
        }
        return OUTROS;
    }

    /** Domínio para a tabela de sites: sem "www.", com a porta quando não é a padrão; páginas do navegador e arquivos à parte */
    public static String dominio(String url) {
        URI u = uri(url);
        if (u == null || u.getScheme() == null) {
            return "(endereço inválido)";
        }
        String esquema = u.getScheme().toLowerCase(Locale.ROOT);
        if (esquema.equals("file")) {
            return "(arquivo local)";
        }
        if (!esquema.equals("http") && !esquema.equals("https")) {
            return "(página do navegador)";
        }
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        return u.getPort() > 0 ? host + ":" + u.getPort() : host;
    }

    /** "1doc.com.br" vale para araraquara.1doc.com.br, mas não para meu1doc.com.br */
    static boolean pertence(String host, Collection<String> bases) {
        for (String b : bases) {
            String base = b == null ? "" : b.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\*?\\.", "");
            if (!base.isEmpty() && (host.equals(base) || host.endsWith("." + base))) {
                return true;
            }
        }
        return false;
    }

    private static URI uri(String url) {
        if (url == null) {
            return null;
        }
        try {
            return URI.create(url.strip());
        } catch (IllegalArgumentException e) {
            // endereço com caractere que o URI não aceita: tenta só até o caminho
            int q = url.indexOf('?');
            try {
                return URI.create((q > 0 ? url.substring(0, q) : url).replace(" ", "%20"));
            } catch (IllegalArgumentException e2) {
                return null;
            }
        }
    }

}
