package cn.iocoder.yudao.module.logs.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static cn.iocoder.yudao.framework.excel.core.util.Pdf.texto;
import static cn.iocoder.yudao.framework.excel.core.util.Pdf.textoCss;
import static cn.iocoder.yudao.module.logs.service.RelatorioHistoricoHtml.cabecalho;
import static cn.iocoder.yudao.module.logs.service.RelatorioHistoricoHtml.horas;
import static cn.iocoder.yudao.module.logs.service.RelatorioHistoricoHtml.kpi;
import static cn.iocoder.yudao.module.logs.service.RelatorioHistoricoHtml.numero;
import static cn.iocoder.yudao.module.logs.service.RelatorioHistoricoHtml.pct;

/**
 * XHTML do Relatório de Navegação pelo firewall (Web Filter do FortiGate), no mesmo visual do relatório do histórico do
 * navegador: cabeçalho do órgão, números principais, categorias, sites, máquinas e os últimos bloqueios.
 */
final class RelatorioNavegacaoHtml {

    record Dados(CabecalhoRelatorioService.Cabecalho cabecalho, String analista, LocalDateTime emitido,
                 List<String> filtro, NavegacaoService.Resumo r, List<NavegacaoService.Acesso> bloqueios) {
    }

    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private RelatorioNavegacaoHtml() {
    }

    static String montar(Dados d) {
        NavegacaoService.Resumo r = d.r();
        StringBuilder h = new StringBuilder(48_000);
        String rodape = "Relatório de Navegação (firewall) — " + d.emitido().format(DIA_HORA) + " — DOCUMENTO RESTRITO";
        h.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"/><title>Relatório de Navegação</title><style>")
                .append(RelatorioHistoricoHtml.CSS.replace("@RODAPE@", textoCss(rodape)))
                .append("</style></head><body>");

        cabecalho(h, d.cabecalho());
        h.append("<h1>Relatório de Navegação na Internet</h1><p class=\"meta\">Fonte: Web Filter do firewall (FortiGate)")
                .append(" · Período: ").append(texto(r.periodo()));
        for (String f : d.filtro()) {
            h.append(" · ").append(texto(f));
        }
        h.append("<br/>Emitido em ").append(d.emitido().format(DIA_HORA));
        if (d.analista() != null) {
            h.append(" por ").append(texto(d.analista()));
        }
        h.append("</p>");

        h.append("<table class=\"kpis\"><tr>");
        kpi(h, numero(r.acessos()), "acessos registrados");
        kpi(h, numero(r.bloqueados()), "acessos bloqueados (" + pct(r.acessos() == 0 ? 0 : 100.0 * r.bloqueados() / r.acessos()) + ")");
        kpi(h, numero(r.sites()), "sites diferentes");
        kpi(h, numero(r.ips()), "máquinas (IPs)");
        kpi(h, horas(r.minutos() * 60), "tempo estimado de navegação");
        h.append("</tr></table>");

        // ------------------------------------------------------------ categorias
        h.append("<h2>1. Categorias do firewall</h2>");
        long maxCat = r.categorias().stream().mapToLong(NavegacaoService.Item::minutos).max().orElse(0);
        if (r.categorias().isEmpty()) {
            h.append("<p>Nenhum acesso no filtro.</p>");
        } else {
            h.append("<table class=\"barras\">");
            for (NavegacaoService.Item c : r.categorias()) {
                double w = maxCat == 0 ? 0.5 : Math.max(0.5, 100.0 * c.minutos() / maxCat);
                h.append("<tr><td class=\"rot\">").append(texto(rotulo(c.valor()))).append("</td><td class=\"trilho\"><div class=\"bh alheio\" style=\"width:")
                        .append(String.format(java.util.Locale.ROOT, "%.1f", w)).append("%\"></div></td><td class=\"val\">")
                        .append(horas(c.minutos() * 60)).append("</td></tr>");
            }
            h.append("</table>");
            itens(h, "Categoria", r.categorias(), r.minutos());
        }

        // ------------------------------------------------------------ sites
        h.append("<h2>2. Sites mais acessados</h2>");
        if (r.sitesMais().isEmpty()) {
            h.append("<p>Nenhum.</p>");
        } else {
            itens(h, "Site", r.sitesMais(), r.minutos());
        }

        // ------------------------------------------------------------ máquinas e pessoas
        h.append("<h2>3. Máquinas e pessoas</h2>");
        if (r.quem().isEmpty()) {
            h.append("<p>Nenhuma.</p>");
        } else {
            h.append("<table class=\"dados\"><thead><tr><th>IP</th><th>Máquina</th><th>Pessoa</th><th>Unidade</th>")
                    .append("<th class=\"n\">Tempo estimado</th><th class=\"n\">Acessos</th><th class=\"n\">Bloqueados</th></tr></thead><tbody>");
            for (NavegacaoService.ItemIp i : r.quem()) {
                NavegacaoService.Quem q = i.quem();
                h.append("<tr><td>").append(texto(q == null ? "" : q.ip())).append("</td><td>").append(texto(q == null ? "" : q.maquina()))
                        .append("</td><td>").append(texto(q == null ? "" : q.usuario())).append("</td><td>")
                        .append(texto(q == null ? "" : q.unidade())).append("</td><td class=\"n\">").append(horas(i.minutos() * 60))
                        .append("</td><td class=\"n\">").append(numero(i.total())).append("</td><td class=\"n\">")
                        .append(numero(i.bloqueados())).append("</td></tr>");
            }
            h.append("</tbody></table><p class=\"nota\">A pessoa vem do usuário do firewall ou, sem ele, da máquina que tem ")
                    .append("hoje aquele IP no inventário; com DHCP o IP pode ter sido de outra máquina na época.</p>");
        }

        // ------------------------------------------------------------ bloqueios
        h.append("<h2>4. Últimos acessos bloqueados</h2>");
        if (d.bloqueios().isEmpty()) {
            h.append("<p>Nenhum acesso bloqueado no filtro.</p>");
        } else {
            h.append("<table class=\"dados\"><thead><tr><th>Data/hora</th><th>Site</th><th>Categoria</th><th>Pessoa ou máquina</th>")
                    .append("</tr></thead><tbody>");
            for (NavegacaoService.Acesso a : d.bloqueios()) {
                NavegacaoService.Quem q = a.quem();
                String quem = a.loginFortigate() != null ? a.loginFortigate()
                        : q == null ? "" : q.usuario() != null ? q.usuario() : q.maquina() != null ? q.maquina() : q.ip();
                h.append("<tr><td class=\"sem-quebra\">").append(a.momento().format(DIA_HORA)).append("</td><td>")
                        .append(texto(a.site())).append("</td><td>").append(texto(rotulo(a.categoria()))).append("</td><td>")
                        .append(texto(quem)).append("</td></tr>");
            }
            h.append("</tbody></table><p class=\"nota\">Os ").append(d.bloqueios().size())
                    .append(" mais recentes. A lista completa sai no Exportar da tela.</p>");
        }

        h.append("<p class=\"nota\" style=\"margin-top:10px\">Tempo estimado pela soma das sessões de navegação de cada máquina. ")
                .append("A categoria é a do firewall e não avalia, por si só, se o acesso teve finalidade de trabalho.</p>");
        h.append("<table class=\"assinaturas\"><tr><td><div class=\"linha\"></div>Responsável pela análise</td>")
                .append("<td><div class=\"linha\"></div>Ciência da chefia</td></tr></table>");
        h.append("</body></html>");
        return h.toString();
    }

    private static void itens(StringBuilder h, String coluna, List<NavegacaoService.Item> itens, long minutosTotal) {
        h.append("<table class=\"dados\"><thead><tr><th>").append(coluna).append("</th><th class=\"n\">Tempo estimado</th>")
                .append("<th class=\"n\">% do tempo</th><th class=\"n\">Acessos</th><th class=\"n\">Bloqueados</th></tr></thead><tbody>");
        for (NavegacaoService.Item i : itens) {
            h.append("<tr><td>").append(texto(rotulo(i.valor()))).append("</td><td class=\"n\">").append(horas(i.minutos() * 60))
                    .append("</td><td class=\"n\">").append(pct(minutosTotal == 0 ? 0 : 100.0 * i.minutos() / minutosTotal))
                    .append("</td><td class=\"n\">").append(numero(i.total())).append("</td><td class=\"n\">")
                    .append(numero(i.bloqueados())).append("</td></tr>");
        }
        h.append("</tbody></table>");
    }

    private static String rotulo(String valor) {
        return valor == null || valor.isBlank() ? "(sem categoria)" : valor;
    }

}
