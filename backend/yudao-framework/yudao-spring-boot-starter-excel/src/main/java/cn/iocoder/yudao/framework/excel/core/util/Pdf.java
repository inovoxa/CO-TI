package cn.iocoder.yudao.framework.excel.core.util;

import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import jakarta.servlet.http.HttpServletResponse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.CharsetEncoder;

/**
 * Relatório em PDF a partir de um XHTML com CSS (openhtmltopdf). O documento é montado inteiro em memória antes de
 * responder: se falhar no meio, o usuário recebe o erro, e não um PDF corrompido.
 *
 * <p>Usa as fontes padrão do PDF (Helvetica), que cobrem o português, mas não emojis nem outras escritas: o texto que vem
 * de fora passa por {@link #texto}, que escapa o HTML e tira os caracteres que a fonte não tem (sem isso eles sairiam
 * como "#").
 *
 * <p>No CSS, {@code @page} define margens, rodapé ({@code @bottom-left}) e número de página
 * ({@code counter(page)} de {@code counter(pages)}).
 */
public final class Pdf {

    private static final String TIPO_PDF = "application/pdf";

    private Pdf() {
    }

    /** @param xhtml documento bem formado (XML): tags fechadas e {@code &} escapado */
    public static byte[] gerar(String xhtml) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try {
            PdfRendererBuilder b = new PdfRendererBuilder();
            b.useFastMode();
            b.withHtmlContent(xhtml, null);
            b.toStream(saida);
            b.run();
        } catch (IOException e) {
            throw new IllegalStateException("não foi possível gerar o PDF", e);
        }
        return saida.toByteArray();
    }

    public static void responder(HttpServletResponse resposta, String arquivo, byte[] conteudo) throws IOException {
        resposta.setContentType(TIPO_PDF);
        resposta.setContentLength(conteudo.length);
        resposta.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(arquivo));
        resposta.getOutputStream().write(conteudo);
    }

    /** Texto de fora para dentro do XHTML: escapa e tira o que a fonte do PDF não desenha (emojis, por exemplo). */
    public static String texto(Object valor) {
        if (valor == null) {
            return "";
        }
        String s = String.valueOf(valor);
        CharsetEncoder fonte = java.nio.charset.Charset.forName("windows-1252").newEncoder();
        StringBuilder out = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            switch (cp) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> {
                    if (Character.isBmpCodePoint(cp) && !Character.isISOControl(cp) && fonte.canEncode((char) cp)) {
                        out.append((char) cp);
                    } else if (cp == '\n' || cp == '\t') {
                        out.append(' ');
                    }
                }
            }
        });
        return out.toString().replaceAll(" {2,}", " ").strip();
    }

    /**
     * Para uma string do CSS ({@code content: "..."}), como o rodapé. O &lt;style&gt; também é lido como XML, então o
     * escape de {@code &} e {@code <} continua; aspas e barra invertida saem, porque fechariam a string.
     */
    public static String textoCss(String valor) {
        return texto(valor).replace("&quot;", "").replace("&#39;", "").replace("\\", "");
    }

}
