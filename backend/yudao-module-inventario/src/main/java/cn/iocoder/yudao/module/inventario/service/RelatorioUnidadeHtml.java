package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.excel.core.util.Pdf.texto;

/**
 * XHTML do Relatório de equipamentos (por unidade): resumo, os ativos separados por tipo, o que a descoberta achou na rede
 * sem cadastro e as assinaturas da conferência. Cada linha tem a caixinha "Conf." para marcar na conferência física.
 */
final class RelatorioUnidadeHtml {

    /** Cabeçalho do órgão (o mesmo dos outros relatórios em PDF) */
    record Cabecalho(String orgao, String setor, String endereco, String logoDataUrl) {
    }

    /** Equipamento achado na rede sem cadastro */
    record Desconhecido(String ip, String mac, String fabricante, String nome, LocalDateTime ultimaVez) {
    }

    record Dados(Cabecalho cabecalho, String titulo, List<String> filtro, String emitidoPor, LocalDateTime emitido,
                 List<AtivoVOs.Resp> ativos, Map<Long, Integer> tonerMaisBaixo, List<Desconhecido> desconhecidos,
                 int desconhecidosTotal) {
    }

    /** Grupo do relatório: título e os tipos de ativo que entram */
    private record Grupo(String titulo, Set<String> tipos) {
    }

    private static final List<Grupo> GRUPOS = List.of(
            new Grupo("Computadores e notebooks", Set.of("desktop", "notebook")),
            new Grupo("Servidores", Set.of("servidor", "virtual")),
            new Grupo("Impressoras", Set.of("impressora")),
            new Grupo("Telefones", Set.of("telefone")),
            new Grupo("Monitores", Set.of("monitor")),
            new Grupo("Rede e outros equipamentos", Set.of("rede", "outro")));

    private static final Map<String, String> TIPOS = Map.of("desktop", "Desktop", "notebook", "Notebook", "servidor", "Servidor",
            "virtual", "Máquina virtual", "impressora", "Impressora", "monitor", "Monitor", "rede", "Rede", "telefone", "Telefone",
            "outro", "Outro");
    private static final Map<String, String> SITUACOES = Map.of("em_uso", "Em uso", "estoque", "Estoque", "manutencao", "Manutenção",
            "baixado", "Baixado");
    /** Abaixo disto o toner entra como alerta (o mesmo padrão da regra "Suprimento acabando") */
    static final int TONER_BAIXO = 10;

    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    static final String CSS = """
            @page { size: A4 landscape; margin: 14mm 12mm 16mm 12mm;
              @bottom-left { content: "@RODAPE@"; font-family: Helvetica, sans-serif; font-size: 7.5pt; color: #7a8594; }
              @bottom-right { content: "Página " counter(page) " de " counter(pages); font-family: Helvetica, sans-serif;
                font-size: 7.5pt; color: #7a8594; } }
            body { font-family: Helvetica, Arial, sans-serif; font-size: 9pt; color: #1d2530; line-height: 1.3; }
            .faixa { height: 3px; background: #1F4E79; margin-bottom: 10px; }
            .cabecalho { margin-bottom: 6px; }
            .cabecalho td { vertical-align: middle; }
            .cabecalho .logo { width: 1%; padding-right: 12px; }
            .cabecalho .logo img { max-height: 52px; max-width: 160px; }
            .nome-orgao { font-size: 12.5pt; font-weight: bold; }
            .setor { font-size: 10pt; color: #39424e; }
            .endereco { font-size: 8pt; color: #5F6B7A; }
            h1 { font-size: 18pt; color: #1F4E79; margin: 0 0 2px 0; }
            h2 { font-size: 12pt; color: #1F4E79; margin: 14px 0 4px 0; page-break-after: avoid; }
            .meta { color: #5F6B7A; margin: 0 0 10px 0; }
            .nota { color: #5F6B7A; font-size: 7.5pt; margin: 3px 0 0 0; }
            table { border-collapse: collapse; width: 100%; }
            .kpis td { background: #F3F6FA; text-align: center; padding: 7px 4px; border-left: 3px solid #fff; vertical-align: top; }
            .kv { font-size: 16pt; font-weight: bold; color: #1F4E79; }
            .kv.alerta { color: #9b2c2c; }
            .kr { font-size: 7.5pt; color: #5F6B7A; }
            .dados { margin-top: 4px; page-break-inside: auto; -fs-table-paginate: paginate; }
            .dados th { background: #1F4E79; color: #fff; text-align: left; padding: 3px 5px; font-size: 8pt; }
            .dados td { padding: 3px 5px; border-bottom: 1px solid #D5DCE5; font-size: 8pt; vertical-align: top; }
            .dados tr { page-break-inside: avoid; }
            .dados tbody tr:nth-child(even) td { background: #F3F6FA; }
            .sub { color: #5F6B7A; font-size: 7pt; }
            .alerta { color: #9b2c2c; }
            .conf { width: 26px; text-align: center; }
            .caixa { display: inline-block; width: 9px; height: 9px; border: 1px solid #39424e; }
            .n { text-align: right; }
            .assinaturas { margin-top: 40px; page-break-inside: avoid; }
            .assinaturas td { width: 33%; text-align: center; color: #5F6B7A; font-size: 8.5pt; padding: 0 18px; }
            .linha { border-top: 1px solid #39424e; margin-bottom: 4px; }
            """;

    private RelatorioUnidadeHtml() {
    }

    static String montar(Dados d) {
        StringBuilder h = new StringBuilder(64_000);
        String rodape = "Relatório de equipamentos — " + d.titulo() + " — " + d.emitido().format(DIA_HORA);
        h.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"/><title>Relatório de equipamentos</title><style>")
                .append(CSS.replace("@RODAPE@", textoCss(rodape))).append("</style></head><body>");
        cabecalho(h, d.cabecalho());
        h.append("<h1>Relatório de equipamentos</h1><p class=\"meta\"><b>").append(texto(d.titulo())).append("</b>");
        for (String f : d.filtro()) {
            h.append(" · ").append(texto(f));
        }
        h.append("<br/>Emitido em ").append(d.emitido().format(DIA_HORA));
        if (d.emitidoPor() != null) {
            h.append(" por ").append(texto(d.emitidoPor()));
        }
        h.append("</p>");

        // ------------------------------------------------------------ resumo
        Map<Grupo, List<AtivoVOs.Resp>> porGrupo = new LinkedHashMap<>();
        GRUPOS.forEach(g -> porGrupo.put(g, new ArrayList<>()));
        for (AtivoVOs.Resp a : d.ativos()) {
            Grupo g = GRUPOS.stream().filter(x -> x.tipos().contains(a.getTipo())).findFirst().orElse(GRUPOS.get(GRUPOS.size() - 1));
            porGrupo.get(g).add(a);
        }
        long semContato = d.ativos().stream().filter(a -> Boolean.TRUE.equals(a.getSemContato())).count();
        long semSuporte = d.ativos().stream().filter(a -> Boolean.TRUE.equals(a.getSoSemSuporte())).count();
        long antivirus = d.ativos().stream().filter(RelatorioUnidadeHtml::antivirusComProblema).count();
        long toner = d.tonerMaisBaixo().values().stream().filter(p -> p < TONER_BAIXO).count();

        h.append("<table class=\"kpis\"><tr>");
        kpi(h, d.ativos().size(), "equipamentos", false);
        for (Map.Entry<Grupo, List<AtivoVOs.Resp>> e : porGrupo.entrySet()) {
            if (!e.getValue().isEmpty()) {
                kpi(h, e.getValue().size(), e.getKey().titulo().toLowerCase(Locale.ROOT), false);
            }
        }
        h.append("</tr></table><table class=\"kpis\" style=\"margin-top:4px\"><tr>");
        kpi(h, semContato, "sem comunicação", semContato > 0);
        kpi(h, semSuporte, "sistema sem suporte", semSuporte > 0);
        kpi(h, antivirus, "antivírus com problema", antivirus > 0);
        kpi(h, toner, "impressoras com toner abaixo de " + TONER_BAIXO + "%", toner > 0);
        kpi(h, d.desconhecidosTotal(), "na rede sem cadastro", d.desconhecidosTotal() > 0);
        h.append("</tr></table>");

        // ------------------------------------------------------------ listas por tipo
        int secao = 1;
        for (Map.Entry<Grupo, List<AtivoVOs.Resp>> e : porGrupo.entrySet()) {
            List<AtivoVOs.Resp> l = e.getValue();
            if (l.isEmpty()) {
                continue;
            }
            h.append("<h2>").append(secao++).append(". ").append(texto(e.getKey().titulo())).append(" (").append(l.size()).append(")</h2>");
            switch (e.getKey().titulo()) {
                case "Computadores e notebooks", "Servidores" -> tabela(h, l, List.of(
                        col("Nome", a -> texto(a.getNome()) + sub(TIPOS.get(a.getTipo()) + situacaoSeNaoEmUso(a))),
                        col("Patrimônio / Série", a -> texto(a.getPatrimonio()) + sub(a.getNumeroSerie())),
                        col("Modelo", a -> texto(a.getModelo()) + sub(a.getFabricante())),
                        col("Usuário", a -> texto(a.getUsuarioNome() != null ? a.getUsuarioNome() : a.getUsuarioLogin())),
                        col("Sistema", a -> texto(a.getSoNome()) + sub(a.getSoVersao())),
                        col("Processador / Memória", a -> texto(a.getCpu()) + sub(gb(a.getMemoriaMb()))),
                        col("Disco", a -> texto(gb(a.getDiscoTotalMb())) + sub(disco(a.getDiscoTipo()))),
                        col("IP", a -> texto(a.getIp())),
                        col("Último contato", a -> data(a.getUltimoContato())),
                        col("Alertas", a -> "<span class=\"alerta\">" + texto(String.join("; ", alertas(a))) + "</span>")));
                case "Impressoras" -> tabela(h, l, List.of(
                        col("Nome", a -> texto(a.getNome()) + sub(situacaoSeNaoEmUso(a).replaceFirst("^ · ", ""))),
                        col("Patrimônio / Série", a -> texto(a.getPatrimonio()) + sub(a.getNumeroSerie())),
                        col("Modelo", a -> texto(a.getModelo()) + sub(a.getFabricante())),
                        col("IP", a -> texto(a.getIp())),
                        col("Localização", a -> texto(a.getLocalizacao())),
                        col("Páginas", a -> a.getPaginas() == null ? "" : String.format(Locale.forLanguageTag("pt-BR"), "%,d", a.getPaginas())),
                        col("Toner mais baixo", a -> {
                            Integer p = d.tonerMaisBaixo().get(a.getId());
                            return p == null ? "" : p < TONER_BAIXO ? "<span class=\"alerta\">" + p + "%</span>" : p + "%";
                        }),
                        col("Último contato", a -> data(a.getUltimoContato()))));
                case "Telefones" -> tabela(h, l, List.of(
                        col("Nome", a -> texto(a.getNome())),
                        col("Ramal", a -> texto(a.getRamal())),
                        col("Patrimônio / Série", a -> texto(a.getPatrimonio()) + sub(a.getNumeroSerie())),
                        col("Modelo", a -> texto(a.getModelo()) + sub(a.getFabricante())),
                        col("IP", a -> texto(a.getIp())),
                        col("MAC", a -> texto(a.getMac())),
                        col("Firmware", a -> texto(a.getFirmware())),
                        col("Último contato", a -> data(a.getUltimoContato()))));
                case "Monitores" -> tabela(h, l, List.of(
                        col("Nome", a -> texto(a.getNome())),
                        col("Patrimônio / Série", a -> texto(a.getPatrimonio()) + sub(a.getNumeroSerie())),
                        col("Modelo", a -> texto(a.getModelo()) + sub(a.getFabricante())),
                        col("Usuário", a -> texto(a.getUsuarioNome() != null ? a.getUsuarioNome() : a.getUsuarioLogin())),
                        col("Situação", a -> texto(SITUACOES.getOrDefault(a.getSituacao(), a.getSituacao())))));
                default -> tabela(h, l, List.of(
                        col("Nome", a -> texto(a.getNome()) + sub(TIPOS.get(a.getTipo()))),
                        col("Patrimônio / Série", a -> texto(a.getPatrimonio()) + sub(a.getNumeroSerie())),
                        col("Modelo", a -> texto(a.getModelo()) + sub(a.getFabricante())),
                        col("IP", a -> texto(a.getIp())),
                        col("MAC", a -> texto(a.getMac())),
                        col("Firmware", a -> texto(a.getFirmware())),
                        col("Localização", a -> texto(a.getLocalizacao())),
                        col("Último contato", a -> data(a.getUltimoContato()))));
            }
        }
        if (d.ativos().isEmpty()) {
            h.append("<p>Nenhum equipamento cadastrado no filtro.</p>");
        }

        // ------------------------------------------------------------ rede sem cadastro
        h.append("<h2>").append(secao).append(". Equipamentos na rede sem cadastro (").append(d.desconhecidosTotal()).append(")</h2>");
        if (d.desconhecidos().isEmpty()) {
            h.append("<p>Nenhum: tudo o que a descoberta de rede achou está cadastrado ou foi marcado como ignorado.</p>");
        } else {
            h.append("<table class=\"dados\"><thead><tr><th class=\"conf\">Conf.</th><th>IP</th><th>MAC</th><th>Fabricante (pelo MAC)</th>")
                    .append("<th>Nome na rede</th><th>Visto pela última vez</th><th>O que é</th></tr></thead><tbody>");
            for (Desconhecido x : d.desconhecidos()) {
                h.append("<tr><td class=\"conf\"><span class=\"caixa\"></span></td><td>").append(texto(x.ip())).append("</td><td>")
                        .append(texto(x.mac())).append("</td><td>").append(texto(x.fabricante())).append("</td><td>")
                        .append(texto(x.nome())).append("</td><td>").append(data(x.ultimaVez())).append("</td><td></td></tr>");
            }
            h.append("</tbody></table>");
            if (d.desconhecidosTotal() > d.desconhecidos().size()) {
                h.append("<p class=\"nota\">Os ").append(d.desconhecidos().size()).append(" vistos mais recentemente de ")
                        .append(d.desconhecidosTotal()).append(". A lista completa está em Inventário › Rede.</p>");
            }
            h.append("<p class=\"nota\">Achados pela descoberta de rede dos agentes na rede da unidade. A coluna \"O que é\" fica ")
                    .append("para anotar na conferência (impressora, celular pessoal, equipamento de terceiro...).</p>");
        }

        // ------------------------------------------------------------ conferência
        h.append("<p class=\"nota\" style=\"margin-top:14px\">Conferência: marque a caixa \"Conf.\" de cada equipamento encontrado ")
                .append("na unidade e anote ao lado o que não for encontrado ou estiver diferente.</p>");
        h.append("<table class=\"assinaturas\"><tr><td><div class=\"linha\"></div>Conferido por (nome e matrícula)</td>")
                .append("<td><div class=\"linha\"></div>Responsável pela unidade</td>")
                .append("<td><div class=\"linha\"></div>Data da conferência: ____/____/________</td></tr></table>");
        h.append("</body></html>");
        return h.toString();
    }

    private static String textoCss(String s) {
        return Pdf.textoCss(s);
    }

    private record Coluna(String titulo, Function<AtivoVOs.Resp, String> valor) {
    }

    private static Coluna col(String titulo, Function<AtivoVOs.Resp, String> valor) {
        return new Coluna(titulo, valor);
    }

    private static void tabela(StringBuilder h, List<AtivoVOs.Resp> l, List<Coluna> colunas) {
        h.append("<table class=\"dados\"><thead><tr><th class=\"conf\">Conf.</th>");
        colunas.forEach(c -> h.append("<th>").append(texto(c.titulo())).append("</th>"));
        h.append("</tr></thead><tbody>");
        for (AtivoVOs.Resp a : l) {
            h.append("<tr><td class=\"conf\"><span class=\"caixa\"></span></td>");
            colunas.forEach(c -> h.append("<td>").append(Objects.toString(c.valor().apply(a), "")).append("</td>"));
            h.append("</tr>");
        }
        h.append("</tbody></table>");
    }

    static List<String> alertas(AtivoVOs.Resp a) {
        List<String> l = new ArrayList<>();
        if (Boolean.TRUE.equals(a.getSemContato())) {
            l.add("sem comunicação");
        }
        if (Boolean.TRUE.equals(a.getSoSemSuporte())) {
            l.add("sistema sem suporte");
        }
        if (antivirusComProblema(a)) {
            l.add("antivírus " + a.getAntivirus());
        }
        return l;
    }

    private static boolean antivirusComProblema(AtivoVOs.Resp a) {
        return !"manual".equals(a.getOrigem()) && ("desatualizado".equals(a.getAntivirus()) || "ausente".equals(a.getAntivirus()))
                && Set.of("desktop", "notebook", "servidor", "virtual").contains(a.getTipo());
    }

    private static String situacaoSeNaoEmUso(AtivoVOs.Resp a) {
        return a.getSituacao() == null || "em_uso".equals(a.getSituacao()) ? ""
                : " · " + SITUACOES.getOrDefault(a.getSituacao(), a.getSituacao());
    }

    private static String sub(String s) {
        return s == null || s.isBlank() ? "" : "<br/><span class=\"sub\">" + texto(s) + "</span>";
    }

    private static String gb(Number mb) {
        if (mb == null) {
            return null;
        }
        double g = mb.doubleValue() / 1024;
        return (g >= 100 ? String.valueOf(Math.round(g)) : String.format(Locale.forLanguageTag("pt-BR"), "%.1f", g)) + " GB";
    }

    private static String disco(String tipo) {
        return tipo == null ? null : switch (tipo) {
            case "ssd" -> "SSD";
            case "hdd" -> "HD";
            case "misto" -> "SSD + HD";
            default -> null;
        };
    }

    private static String data(LocalDateTime t) {
        return t == null ? "" : t.format(DIA);
    }

    private static void kpi(StringBuilder h, long valor, String rotulo, boolean alerta) {
        h.append("<td><div class=\"kv").append(alerta ? " alerta" : "").append("\">").append(valor).append("</div><div class=\"kr\">")
                .append(texto(rotulo)).append("</div></td>");
    }

    private static void cabecalho(StringBuilder h, Cabecalho c) {
        boolean temTexto = c != null && (c.orgao() != null || c.setor() != null || c.endereco() != null);
        if (c != null && (c.logoDataUrl() != null || temTexto)) {
            h.append("<table class=\"cabecalho\"><tr>");
            if (c.logoDataUrl() != null) {
                h.append("<td class=\"logo\"><img src=\"").append(c.logoDataUrl()).append("\" alt=\"\"/></td>");
            }
            h.append("<td>");
            if (c.orgao() != null) {
                h.append("<div class=\"nome-orgao\">").append(texto(c.orgao())).append("</div>");
            }
            if (c.setor() != null) {
                h.append("<div class=\"setor\">").append(texto(c.setor())).append("</div>");
            }
            if (c.endereco() != null) {
                h.append("<div class=\"endereco\">").append(texto(c.endereco())).append("</div>");
            }
            h.append("</td></tr></table>");
        }
        h.append("<div class=\"faixa\"></div>");
    }

}
