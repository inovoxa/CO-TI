package cn.iocoder.yudao.module.logs.service;

import cn.iocoder.yudao.module.logs.dominio.AnaliseHistorico;
import cn.iocoder.yudao.module.logs.dominio.CategoriaSite;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.excel.core.util.Pdf.texto;
import static cn.iocoder.yudao.framework.excel.core.util.Pdf.textoCss;

/**
 * XHTML do Relatório Executivo de Acessos, que o openhtmltopdf converte em PDF. Os gráficos são barras de CSS (sem
 * imagem), para o PDF ficar leve e o texto continuar pesquisável.
 *
 * <p>Diferente da versão feita à mão: um número só de pesquisas em todo o relatório; sites, locais e categorias ordenados
 * pelo tempo, e não pelas visitas (o Maps grava uma a cada movimento); todos os links do período com data e hora; e
 * locais do Maps e nomes de arquivos só com o detalhamento marcado. O cabeçalho (logo, órgão e setor) vem do cadastro da tela.
 */
final class RelatorioHistoricoHtml {

    record Dados(String nome, String login, String estacao, String perfil, List<String> institucionais,
                 boolean detalhamento, String analista, HistoricoNavegadorService.Origem origem,
                 AnaliseHistorico.Resultado r, CabecalhoRelatorioService.Cabecalho cabecalho) {
    }

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DIA_HORA_SEG = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter DIA_CURTO = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIAS_SEMANA = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};

    private RelatorioHistoricoHtml() {
    }

    static String montar(Dados d) {
        AnaliseHistorico.Resultado r = d.r();
        StringBuilder h = new StringBuilder(64_000);
        String rodape = "Relatório Executivo de Acessos — " + d.login() + " — DOCUMENTO RESTRITO — SHA-256 "
                + d.origem().sha256().substring(0, 16) + "…";
        h.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"/><title>Relatório Executivo de Acessos</title><style>")
                .append(CSS.replace("@RODAPE@", textoCss(rodape)))
                .append("</style></head><body>");

        // ------------------------------------------------------------ cabeçalho e números principais
        cabecalho(h, d.cabecalho());
        h.append("<h1>Relatório Executivo de Acessos à Internet</h1><p class=\"meta\">");
        h.append("Usuário <b>").append(texto(d.nome())).append("</b>");
        if (d.login() != null && !d.login().equalsIgnoreCase(d.nome())) {
            h.append(" (").append(texto(d.login())).append(")");
        }
        if (d.estacao() != null) {
            h.append(" · Estação ").append(texto(d.estacao()));
        }
        if (d.perfil() != null) {
            h.append(" · Perfil do Chrome \"").append(texto(d.perfil())).append("\"");
        }
        h.append("<br/>Período analisado: ").append(dia(r.de())).append(" a ").append(dia(r.ate()))
                .append(" · Emitido em ").append(d.origem().recebidoEm().format(DIA_HORA));
        if (d.analista() != null) {
            h.append(" por ").append(texto(d.analista()));
        }
        h.append("</p>");

        double trabalho = r.percentual(CategoriaSite.Grupo.TRABALHO);
        double alheio = r.percentual(CategoriaSite.Grupo.ALHEIO);
        h.append("<table class=\"kpis\"><tr>");
        kpi(h, numero(r.dias()), "dias com navegação");
        kpi(h, horas(r.segundos()), "tempo total estimado de navegação");
        kpi(h, horas(r.mediaDiaria()), "média por dia com navegação");
        kpi(h, pct(trabalho), "do tempo em sistemas e ferramentas de trabalho");
        kpi(h, pct(alheio), "do tempo em notícias, vídeos, redes sociais e compras");
        h.append("</tr></table>");

        // ------------------------------------------------------------ 1. resumo
        h.append("<h2>1. Resumo executivo</h2><ul>");
        h.append("<li>De <b>").append(dia(r.de())).append("</b> a <b>").append(dia(r.ate())).append("</b>, o histórico registrou <b>")
                .append(numero(r.consideradas())).append("</b> visitas a páginas em <b>").append(numero(r.dias()))
                .append("</b> dias, com tempo de navegação estimado em <b>").append(horas(r.segundos()))
                .append("</b> (média de ").append(horas(r.mediaDiaria())).append(" por dia com uso).</li>");
        List<AnaliseHistorico.Categoria> top = r.categorias().stream().filter(c -> c.segundos() > 0).limit(3).toList();
        if (!top.isEmpty()) {
            h.append("<li>A maior parte do tempo estimado foi em ");
            for (int i = 0; i < top.size(); i++) {
                h.append(i == 0 ? "" : i == top.size() - 1 ? " e " : ", ").append("<b>").append(texto(top.get(i).categoria().rotulo()))
                        .append("</b> (").append(pct(100.0 * top.get(i).segundos() / Math.max(1, r.segundos()))).append(")");
            }
            h.append(".</li>");
        }
        h.append("<li>Sistemas institucionais, e-mail e comunicação e documentos de escritório somam <b>").append(pct(trabalho))
                .append("</b> do tempo; portais de notícias, vídeos, redes sociais e compras somam <b>").append(pct(alheio))
                .append("</b>. Os outros <b>").append(pct(r.percentual(CategoriaSite.Grupo.INDEFINIDO)))
                .append("</b> ficaram em mapas, pesquisas e sites que o endereço sozinho não permite classificar.</li>");
        h.append("<li>Foram feitas <b>").append(numero(r.pesquisas())).append("</b> pesquisas no período");
        if (!r.termos().isEmpty()) {
            h.append("; o termo mais frequente foi \"").append(texto(r.termos().get(0).nome())).append("\" (")
                    .append(numero(r.termos().get(0).acessos())).append(" vezes)");
        }
        h.append(".</li>");
        if (r.primeiroHorario() != null) {
            h.append("<li>As visitas ocorreram entre <b>").append(r.primeiroHorario().format(HORA)).append("</b> e <b>")
                    .append(r.ultimoHorario().format(HORA)).append("</b>; ").append(numero(r.fimDeSemana()))
                    .append(" em sábados ou domingos e ").append(numero(r.foraDoHorario()))
                    .append(" antes das 7h ou a partir das 19h.</li>");
        }
        h.append("<li>").append(r.downloads().isEmpty() ? "Nenhum download registrado no período."
                : numero(r.downloads().size()) + " download(s) registrado(s) no período (seção 6).").append("</li>");
        h.append("</ul>");

        // ------------------------------------------------------------ 2. categorias
        h.append("<h2>2. Distribuição do tempo por categoria</h2>");
        long maxCat = r.categorias().stream().mapToLong(AnaliseHistorico.Categoria::segundos).max().orElse(1);
        h.append("<table class=\"barras\">");
        for (AnaliseHistorico.Categoria c : r.categorias()) {
            h.append("<tr><td class=\"rot\">").append(texto(c.categoria().rotulo())).append("</td><td class=\"trilho\">")
                    .append(barraH(c.segundos(), maxCat, c.categoria().grupo())).append("</td><td class=\"val\">")
                    .append(horas(c.segundos())).append("</td></tr>");
        }
        h.append("</table><p class=\"nota legenda\"><span class=\"cor trabalho\"></span> Trabalho")
                .append(" <span class=\"cor alheio\"></span> Alheio ao trabalho <span class=\"cor indefinido\"></span> Não classificável</p>");
        h.append("<table class=\"dados\"><thead><tr><th>Categoria</th><th>Grupo</th><th class=\"n\">Tempo estimado</th>")
                .append("<th class=\"n\">% do tempo</th><th class=\"n\">Visitas</th></tr></thead><tbody>");
        for (AnaliseHistorico.Categoria c : r.categorias()) {
            h.append("<tr><td>").append(texto(c.categoria().rotulo())).append("</td><td>").append(grupo(c.categoria().grupo()))
                    .append("</td><td class=\"n\">").append(horas(c.segundos())).append("</td><td class=\"n\">")
                    .append(pct(100.0 * c.segundos() / Math.max(1, r.segundos()))).append("</td><td class=\"n\">")
                    .append(numero(c.acessos())).append("</td></tr>");
        }
        h.append("</tbody></table><p class=\"nota\">Classificação pelo domínio acessado. Sistemas institucionais considerados: ")
                .append(d.institucionais().isEmpty() ? "nenhum informado" : texto(String.join(", ", d.institucionais())))
                .append(". \"Visitas\" é quantas vezes o navegador registrou uma página; o Google Maps registra uma a cada ")
                .append("movimento ou zoom do mapa, por isso todas as comparações deste relatório usam o tempo estimado.</p>");

        // ------------------------------------------------------------ 3. sites
        h.append("<h2>3. Sites com mais tempo</h2><table class=\"dados\"><thead><tr><th class=\"n\">#</th><th>Domínio</th>")
                .append("<th>Categoria</th><th class=\"n\">Tempo estimado</th><th class=\"n\">Visitas</th></tr></thead><tbody>");
        int i = 1;
        for (AnaliseHistorico.Site s : r.sites()) {
            h.append("<tr><td class=\"n\">").append(i++).append("</td><td>").append(texto(s.dominio())).append("</td><td>")
                    .append(texto(s.categoria().rotulo())).append("</td><td class=\"n\">").append(horas(s.segundos()))
                    .append("</td><td class=\"n\">").append(numero(s.acessos())).append("</td></tr>");
        }
        h.append("</tbody></table><p class=\"nota\">").append(numero(r.sitesDistintos()))
                .append(" domínios diferentes no período. No google.com ficam juntos o Maps e a busca; a categoria mostrada é a de mais tempo.</p>");

        // ------------------------------------------------------------ 4. padrão de uso
        h.append("<div class=\"bloco\"><h2>4. Padrão de uso</h2><h3>Tempo estimado por hora do dia</h3>");
        int primeiraHora = 23, ultimaHora = 0;
        for (int x = 0; x < 24; x++) {
            if (r.porHora()[x] > 0) {
                primeiraHora = Math.min(primeiraHora, x);
                ultimaHora = Math.max(ultimaHora, x);
            }
        }
        // sempre de 7h a 18h, alargando se houve visita antes ou depois
        List<String> rotulosHora = new ArrayList<>();
        List<Long> valoresHora = new ArrayList<>();
        for (int x = Math.min(primeiraHora, 7); x <= Math.max(ultimaHora, 18); x++) {
            rotulosHora.add(x + "h");
            valoresHora.add(r.porHora()[x]);
        }
        colunas(h, rotulosHora, valoresHora);
        h.append("</div><table class=\"lado bloco\"><tr><td><h3>Por dia da semana</h3>");
        List<Long> semana = new ArrayList<>();
        for (long v : r.porDiaSemana()) {
            semana.add(v);
        }
        colunas(h, List.of(DIAS_SEMANA), semana);
        h.append("</td><td><h3>Por mês</h3>");
        colunas(h, r.porMes().keySet().stream().map(m -> m.format(DateTimeFormatter.ofPattern("MM/yyyy"))).toList(),
                new ArrayList<>(r.porMes().values()));
        h.append("</td></tr></table>");
        if (!r.diasMaisLongos().isEmpty()) {
            h.append("<p><b>Dias com mais tempo estimado de navegação:</b> ").append(r.diasMaisLongos().stream()
                    .map(x -> x.dia().format(DIA_CURTO) + " (" + horas(x.segundos()) + ")").collect(Collectors.joining("; ")))
                    .append(".</p>");
        }

        // ------------------------------------------------------------ 5. pesquisas
        h.append("<h2>5. Pesquisas</h2><p><b>").append(numero(r.pesquisas()))
                .append("</b> páginas de resultado de pesquisa abertas no período (Google, Bing e outros buscadores).");
        if (!r.termos().isEmpty()) {
            h.append(" Termos mais frequentes:</p><table class=\"dados curta\"><thead><tr><th>Termo pesquisado</th>")
                    .append("<th class=\"n\">Vezes</th></tr></thead><tbody>");
            for (AnaliseHistorico.Contagem t : r.termos()) {
                h.append("<tr><td>").append(texto(t.nome())).append("</td><td class=\"n\">").append(numero(t.acessos())).append("</td></tr>");
            }
            h.append("</tbody></table><p class=\"nota\">Termos como o nome de um site (\"uol\", \"youtube\") costumam indicar a ")
                    .append("busca usada como atalho para abrir esse site.</p>");
        } else {
            h.append("</p>");
        }

        // ------------------------------------------------------------ 6. downloads
        h.append("<div class=\"bloco\"><h2>6. Downloads</h2>");
        if (r.downloads().isEmpty()) {
            h.append("<p>Nenhum download registrado no período.</p>");
        } else {
            h.append("<table class=\"dados\"><thead><tr><th>Data/hora</th><th>Site de origem</th><th>")
                    .append(d.detalhamento() ? "Arquivo" : "Tipo de arquivo").append("</th></tr></thead><tbody>");
            for (AnaliseHistorico.Download x : r.downloads()) {
                h.append("<tr><td class=\"sem-quebra\">").append(x.momento().format(DIA_HORA)).append("</td><td>")
                        .append(texto(x.site() == null ? "—" : x.site())).append("</td><td>")
                        .append(x.arquivo() == null ? "não informado (download cancelado ou incompleto)"
                                : texto(d.detalhamento() ? x.arquivo() : tipo(x.arquivo()))).append("</td></tr>");
            }
            h.append("</tbody></table>");
        }
        h.append("</div>");

        // ------------------------------------------------------------ 7. detalhamento
        h.append("<h2>7. Detalhamento de conteúdo</h2>");
        if (!d.detalhamento()) {
            h.append("<p>Não incluído neste relatório. No período há <b>").append(numero(r.locaisDistintos()))
                    .append("</b> locais diferentes abertos no Maps. Os nomes dos locais e dos arquivos baixados revelam ")
                    .append("detalhes da vida privada e só devem entrar se forem necessários para a apuração (LGPD, art. 6º, III).</p>");
        } else {
            h.append("<p class=\"nota\">Incluído a pedido de quem gerou o relatório.</p>");
            h.append("<table class=\"lado\"><tr><td><h3>Locais abertos no Maps</h3>");
            if (r.locais().isEmpty()) {
                h.append("<p>Nenhum.</p>");
            } else {
                h.append("<table class=\"dados\"><thead><tr><th>Local</th><th class=\"n\">Tempo</th></tr></thead><tbody>");
                for (AnaliseHistorico.Contagem l : r.locais()) {
                    h.append("<tr><td>").append(texto(l.nome())).append("</td><td class=\"n\">").append(horas(l.segundos())).append("</td></tr>");
                }
                h.append("</tbody></table><p class=\"nota\">").append(numero(r.locaisDistintos())).append(" locais diferentes, pelo tempo.</p>");
            }
            h.append("</td></tr></table>");
        }

        // ------------------------------------------------------------ 8. sites do período: todos os links
        h.append("<h2>8. Sites acessados no período</h2><p class=\"nota\">").append(dia(r.de())).append(" a ").append(dia(r.ate()))
                .append(" · ").append(numero(r.consideradas())).append(" links, do mais recente para o mais antigo");
        if (r.links().size() < r.consideradas()) {
            h.append(" (aqui os ").append(numero(r.links().size())).append(" mais recentes; a lista completa sai no Exportar da tela)");
        }
        h.append(".</p><table class=\"dados links\"><thead><tr><th class=\"quando\">Data/hora</th><th class=\"titulo\">Título</th>")
                .append("<th>Endereço</th></tr></thead><tbody>");
        for (AnaliseHistorico.Link l : r.links()) {
            h.append("<tr><td class=\"sem-quebra\">").append(l.momento().format(DIA_HORA_SEG)).append("</td><td>")
                    .append(texto(cortar(l.titulo(), 120))).append("</td><td class=\"url\">").append(texto(cortar(l.url(), 260)))
                    .append("</td></tr>");
        }
        h.append("</tbody></table>");

        h.append("<table class=\"assinaturas\"><tr><td><div class=\"linha\"></div>Responsável pela análise</td>")
                .append("<td><div class=\"linha\"></div>Ciência da chefia</td></tr></table>");
        h.append("</body></html>");
        return h.toString();
    }

    // ---------------------------------------------------------------- partes

    /** Logo à esquerda e órgão, setor e endereço ao lado; sem cadastro, só a faixa azul */
    static void cabecalho(StringBuilder h, CabecalhoRelatorioService.Cabecalho c) {
        boolean temTexto = c != null && (c.orgao() != null || c.setor() != null || c.endereco() != null);
        if (c != null && (c.logo() != null || temTexto)) {
            h.append("<table class=\"cabecalho\"><tr>");
            if (c.logo() != null) {
                h.append("<td class=\"logo\"><img src=\"").append(c.logoDataUrl()).append("\" alt=\"\"/></td>");
            }
            h.append("<td class=\"orgao\">");
            if (c.orgao() != null) {
                h.append("<div class=\"nome-orgao\">").append(texto(c.orgao())).append("</div>");
            }
            if (c.setor() != null) {
                h.append("<div class=\"setor\">").append(texto(c.setor())).append("</div>");
            }
            if (c.endereco() != null) {
                h.append("<div class=\"endereco\">").append(texto(c.endereco())).append("</div>");
            }
            h.append("</td><td class=\"restrito\">DOCUMENTO RESTRITO</td></tr></table>");
        }
        h.append("<div class=\"faixa\"></div>");
    }

    static void kpi(StringBuilder h, String valor, String rotulo) {
        h.append("<td><div class=\"kv\">").append(valor).append("</div><div class=\"kr\">").append(texto(rotulo)).append("</div></td>");
    }

    private static String barraH(long v, long max, CategoriaSite.Grupo g) {
        double w = max == 0 ? 0 : Math.max(0.5, 100.0 * v / max);
        return "<div class=\"bh " + g.name().toLowerCase(Locale.ROOT) + "\" style=\"width:" + String.format(Locale.ROOT, "%.1f", w) + "%\"></div>";
    }

    /** Colunas verticais com o valor (em horas) em cima e o rótulo embaixo */
    private static void colunas(StringBuilder h, List<String> rotulos, List<Long> valores) {
        long max = valores.stream().mapToLong(Long::longValue).max().orElse(0);
        h.append("<table class=\"colunas\"><tr>");
        for (Long v : valores) {
            int altura = max == 0 ? 0 : (int) Math.round(90.0 * v / max);
            h.append("<td class=\"coluna\"><div class=\"cv\">").append(v == 0 ? "" : horas(v)).append("</div>")
                    .append("<div class=\"cb\" style=\"height:").append(Math.max(altura, v > 0 ? 1 : 0)).append("px\"></div></td>");
        }
        h.append("</tr><tr>");
        for (String rot : rotulos) {
            h.append("<td class=\"cr\">").append(texto(rot)).append("</td>");
        }
        h.append("</tr></table>");
    }

    private static String grupo(CategoriaSite.Grupo g) {
        return switch (g) {
            case TRABALHO -> "Trabalho";
            case ALHEIO -> "Alheio ao trabalho";
            case INDEFINIDO -> "Não classificável";
        };
    }

    /** 58h01; abaixo de uma hora, 0h12 */
    static String horas(long segundos) {
        long min = Math.round(segundos / 60.0);
        return (min / 60) + "h" + String.format("%02d", min % 60);
    }

    static String pct(double p) {
        return String.format(Locale.forLanguageTag("pt-BR"), p >= 10 || p == 0 ? "%.0f%%" : "%.1f%%", p);
    }

    static String numero(long n) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%,d", n);
    }

    private static String dia(LocalDate d) {
        return d == null ? "?" : d.format(DIA);
    }



    /** Endereço do Maps passa de mil caracteres: o relatório mostra o começo */
    private static String cortar(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    /** relatorio.final.pdf → "PDF"; sem extensão → "sem extensão" */
    static String tipo(String arquivo) {
        int p = arquivo == null ? -1 : arquivo.lastIndexOf('.');
        return p < 0 || p == arquivo.length() - 1 ? "sem extensão" : arquivo.substring(p + 1).toUpperCase(Locale.ROOT);
    }

    static final String CSS = """
            @page { size: A4; margin: 16mm 15mm 18mm 15mm;
              @bottom-left { content: "@RODAPE@"; font-family: Helvetica, sans-serif; font-size: 7.5pt; color: #7a8594; }
              @bottom-right { content: "Página " counter(page) " de " counter(pages); font-family: Helvetica, sans-serif;
                font-size: 7.5pt; color: #7a8594; } }
            body { font-family: Helvetica, Arial, sans-serif; font-size: 9.5pt; color: #1d2530; line-height: 1.35; }
            .faixa { height: 3px; background: #1F4E79; margin-bottom: 10px; }
            .cabecalho { margin-bottom: 6px; }
            .cabecalho td { vertical-align: middle; }
            .cabecalho .logo { width: 1%; padding-right: 12px; }
            .cabecalho .logo img { max-height: 52px; max-width: 160px; }
            .nome-orgao { font-size: 12.5pt; font-weight: bold; color: #1d2530; }
            .setor { font-size: 10pt; color: #39424e; }
            .endereco { font-size: 8pt; color: #5F6B7A; }
            .restrito { width: 1%; white-space: nowrap; text-align: right; font-size: 7.5pt; font-weight: bold;
              color: #9b2c2c; letter-spacing: 0.5px; }
            h1 { font-size: 19pt; color: #1F4E79; margin: 0 0 2px 0; }
            h2 { font-size: 12.5pt; color: #1F4E79; margin: 16px 0 6px 0; page-break-after: avoid; }
            h3 { font-size: 9.5pt; margin: 8px 0 4px 0; page-break-after: avoid; }
            .bloco { page-break-inside: avoid; }
            .legenda { margin: 2px 0 6px 0; }
            .cor { display: inline-block; width: 9px; height: 9px; margin-left: 8px; background: #9aa7b5; }
            .cor.trabalho { background: #2E7D4F; }
            .cor.alheio { background: #1F4E79; }
            .meta { color: #5F6B7A; margin: 0 0 10px 0; }
            ul { margin: 4px 0 4px 0; padding-left: 16px; }
            li { margin-bottom: 3px; }
            .nota { color: #5F6B7A; font-size: 8pt; margin: 3px 0 0 0; }
            table { border-collapse: collapse; width: 100%; }
            .kpis td { background: #F3F6FA; text-align: center; padding: 8px 4px; border-left: 3px solid #fff; vertical-align: top; width: 20%; }
            .kv { font-size: 17pt; font-weight: bold; color: #1F4E79; }
            .kr { font-size: 7.5pt; color: #5F6B7A; }
            .dados { margin-top: 6px; page-break-inside: auto; -fs-table-paginate: paginate; }
            .dados th { background: #1F4E79; color: #fff; text-align: left; padding: 4px 6px; font-size: 8.5pt; }
            .dados td { padding: 3px 6px; border-bottom: 1px solid #D5DCE5; font-size: 8.5pt; vertical-align: top; }
            .dados tr { page-break-inside: avoid; }
            .dados tbody tr:nth-child(even) td { background: #F3F6FA; }
            .curta { width: 60%; }
            .links { table-layout: fixed; }
            .links .quando { width: 17%; }
            .links .titulo { width: 33%; }
            .links td { font-size: 7.5pt; padding: 2px 5px; }
            .links .url { word-wrap: break-word; word-break: break-all; color: #1F4E79; }
            .n { text-align: right; }
            .sem-quebra { white-space: nowrap; }
            .barras td { padding: 2px 4px; font-size: 8.5pt; }
            .barras .rot { width: 30%; text-align: right; color: #39424e; }
            .barras .trilho { width: 60%; border-left: 1px solid #9aa7b5; }
            .barras .val { width: 10%; color: #5F6B7A; }
            .bh { height: 11px; background: #9aa7b5; }
            .bh.trabalho { background: #2E7D4F; }
            .bh.alheio { background: #1F4E79; }
            .colunas { table-layout: fixed; margin-top: 4px; }
            .coluna { vertical-align: bottom; height: 108px; text-align: center; padding: 0 3px; border-bottom: 1px solid #9aa7b5; }
            .cb { background: #1F4E79; width: 70%; margin: 0 auto; }
            .cv { font-size: 6.5pt; color: #5F6B7A; }
            .cr { text-align: center; font-size: 7.5pt; color: #39424e; padding-top: 2px; }
            .lado > tbody > tr > td, .lado > tr > td { width: 50%; vertical-align: top; padding-right: 10px; }
            .assinaturas { margin-top: 34px; page-break-inside: avoid; }
            .assinaturas td { width: 50%; text-align: center; color: #5F6B7A; font-size: 8.5pt; padding: 0 20px; }
            .linha { border-top: 1px solid #39424e; margin-bottom: 4px; }
            """;

}
