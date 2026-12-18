package cn.iocoder.yudao.module.itsm.dominio;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.web.util.HtmlUtils;

/**
 * Moldura comum dos e-mails do CTI: faixa com o nome do órgão, cartão branco com o conteúdo do modelo, assinatura e
 * rodapé. Tudo em tabela e estilo na própria tag, que é o que Outlook, Gmail e celulares respeitam.
 * <p>
 * O modelo continua simples de editar: {@code <a class="botao">} vira botão, {@code <table class="dados">} vira a
 * tabela de informações (rótulo à esquerda, valor à direita) e {@code <blockquote>} destaca um texto citado (descrição,
 * andamento, solução). {@code <p class="aviso">} vira uma faixa amarela de atenção.
 */
public final class EmailLayout {

    public static final String COR_TOPO = "#0f2438";
    public static final String COR_BOTAO = "#2563eb";
    private static final String FONTE = "font-family:'Segoe UI',Roboto,Helvetica,Arial,sans-serif;";

    private EmailLayout() {
    }

    /**
     * @param orgao      nome no topo (o nome do remetente; vazio usa "CTI")
     * @param corpo      HTML do modelo já preenchido
     * @param assinatura HTML da assinatura configurada (pode ser vazio)
     * @param rodape     texto puro do rodapé (ex.: "Responda este e-mail para escrever no chamado.")
     * @param marca      linha que vai acima de tudo, pequena (a marca de resposta dos chamados); pode ser null
     */
    public static String montar(String orgao, String corpo, String assinatura, String rodape, String marca) {
        String nome = orgao == null || orgao.isBlank() ? "CTI" : orgao.strip();
        StringBuilder h = new StringBuilder(4096);
        h.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<meta name=\"color-scheme\" content=\"light\"></head>")
                .append("<body style=\"margin:0;padding:0;background:#f1f4f8;").append(FONTE).append("\">");
        if (marca != null && !marca.isBlank()) {
            h.append("<div style=\"padding:8px 16px 0;color:#9aa3af;font-size:11px;text-align:center\">")
                    .append(HtmlUtils.htmlEscape(marca, "UTF-8")).append("</div>");
        }
        h.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f1f4f8\">")
                .append("<tr><td align=\"center\" style=\"padding:20px 12px 28px\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:600px;")
                .append("background:#ffffff;border-radius:10px;overflow:hidden;border:1px solid #e3e8ef\">")
                // topo
                .append("<tr><td style=\"background:").append(COR_TOPO).append(";padding:18px 28px\">")
                .append("<span style=\"display:inline-block;padding:3px 8px;margin-right:10px;border-radius:4px;background:")
                .append(COR_BOTAO).append(";color:#fff;font-size:12px;font-weight:700;letter-spacing:.5px\">CTI</span>")
                .append("<span style=\"color:#ffffff;font-size:16px;font-weight:600;vertical-align:middle\">")
                .append(HtmlUtils.htmlEscape(nome, "UTF-8")).append("</span></td></tr>")
                // conteúdo
                .append("<tr><td style=\"padding:28px 28px 8px;color:#1f2937;font-size:15px;line-height:1.6\">")
                .append(estilizar(corpo)).append("</td></tr>");
        if (assinatura != null && !assinatura.isBlank()) {
            h.append("<tr><td style=\"padding:4px 28px 20px;color:#6b7280;font-size:13px;line-height:1.5\">")
                    .append("<div style=\"border-top:1px solid #eef1f5;padding-top:14px\">").append(assinatura).append("</div></td></tr>");
        }
        h.append("</table>");
        if (rodape != null && !rodape.isBlank()) {
            h.append("<div style=\"max-width:600px;padding:14px 8px 0;color:#9aa3af;font-size:12px;line-height:1.5;text-align:center\">")
                    .append(HtmlUtils.htmlEscape(rodape, "UTF-8")).append("</div>");
        }
        h.append("</td></tr></table></body></html>");
        return h.toString();
    }

    /** Põe o estilo direto nas tags que o modelo marcou; o resto do HTML fica como veio. */
    static String estilizar(String corpo) {
        if (corpo == null || corpo.isBlank()) {
            return "";
        }
        Document d = Jsoup.parseBodyFragment(corpo);
        d.outputSettings().prettyPrint(false);
        for (Element a : d.select("a.botao")) {
            a.removeClass("botao");
            a.attr("style", "display:inline-block;padding:11px 22px;background:" + COR_BOTAO + ";color:#ffffff;"
                    + "text-decoration:none;border-radius:6px;font-weight:600;font-size:14px");
            if (a.parent() != null && "p".equals(a.parent().tagName())) {
                a.parent().attr("style", "margin:22px 0 8px");
            }
        }
        for (Element t : d.select("table.dados")) {
            t.removeClass("dados");
            t.attr("role", "presentation").attr("width", "100%").attr("cellpadding", "0").attr("cellspacing", "0")
                    .attr("style", "border-collapse:collapse;margin:14px 0;font-size:14px;background:#f8fafc;border-radius:6px");
            for (Element tr : t.select("tr")) {
                var tds = tr.select("> td");
                if (!tds.isEmpty()) {
                    tds.get(0).attr("style", "padding:8px 12px;color:#6b7280;width:38%;vertical-align:top;border-bottom:1px solid #eef1f5");
                }
                for (int i = 1; i < tds.size(); i++) {
                    tds.get(i).attr("style", "padding:8px 12px;color:#111827;font-weight:600;vertical-align:top;border-bottom:1px solid #eef1f5");
                }
            }
        }
        for (Element q : d.select("blockquote")) {
            q.attr("style", "margin:14px 0;padding:12px 16px;background:#f8fafc;border-left:4px solid " + COR_BOTAO
                    + ";border-radius:4px;color:#374151;font-size:14px");
        }
        for (Element p : d.select("p.aviso")) {
            p.removeClass("aviso");
            p.attr("style", "margin:14px 0;padding:10px 14px;background:#fff7e6;border-left:4px solid #f59e0b;border-radius:4px;color:#7c4a03;font-size:14px");
        }
        for (Element h : d.select("h2")) {
            h.attr("style", "margin:0 0 12px;font-size:20px;line-height:1.3;color:#111827");
        }
        d.select("[class]").forEach(e -> {
            if (e.className().isBlank()) {
                e.removeAttr("class");
            }
        });
        return d.body().html();
    }

}
