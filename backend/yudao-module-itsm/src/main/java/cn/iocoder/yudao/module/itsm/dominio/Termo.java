package cn.iocoder.yudao.module.itsm.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * Termo de responsabilidade digital, sem banco: o texto exato que a pessoa lê e assina, e o resumo SHA-256 dele. O texto
 * é montado uma vez, na retirada, e guardado; mudar o modelo depois não altera os termos que já existem.
 */
public final class Termo {

    public static final String PENDENTE = "pendente";
    public static final String ASSINADO = "assinado";
    public static final String CANCELADO = "cancelado";

    /** Usado quando o órgão não configurou o próprio texto (Estoque GTI → Texto do termo). */
    public static final String TEXTO_PADRAO = "Declaro ter recebido o bem abaixo, de propriedade do órgão, para uso exclusivo em "
            + "serviço. Comprometo-me a zelar por sua guarda e conservação, a comunicar de imediato à área de TI qualquer defeito, "
            + "perda, furto ou roubo e a devolvê-lo quando solicitado ou ao deixar a função.";

    public static final int TEXTO_MAXIMO = 4000;

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
    private static final DateTimeFormatter DATA_HORA_SEGUNDOS = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    /** O que entra no termo. Campos vazios ficam de fora. */
    public record Dados(long numero, String pessoa, String login, String destino, String texto, String tipoItem, String descricao,
                        String identificador, String linha, String patrimonio, Long chamadoId, LocalDateTime entregueEm,
                        String entreguePor) {
    }

    private Termo() {
    }

    /** O documento em texto puro: é o que a tela mostra, o que se imprime e o que entra no hash. */
    public static String documento(Dados d) {
        StringBuilder s = new StringBuilder();
        s.append("TERMO DE RESPONSABILIDADE DE EQUIPAMENTO\n");
        s.append("Termo nº ").append(d.numero()).append("\n\n");
        s.append("Servidor(a): ").append(limpo(d.pessoa()));
        if (!vazio(d.login())) {
            s.append(" (").append(limpo(d.login())).append(')');
        }
        s.append('\n');
        linha(s, "Setor/Unidade", d.destino());
        s.append('\n').append(vazio(d.texto()) ? TEXTO_PADRAO : d.texto().strip()).append("\n\n");
        s.append("EQUIPAMENTO\n");
        linha(s, "Tipo", d.tipoItem());
        linha(s, "Descrição", d.descricao());
        linha(s, "IMEI, ICCID ou número de série", d.identificador());
        linha(s, "Linha", d.linha());
        linha(s, "Patrimônio", d.patrimonio());
        if (d.chamadoId() != null) {
            linha(s, "Chamado", "#" + d.chamadoId());
        }
        s.append('\n').append("Entregue em ").append(d.entregueEm().format(DATA_HORA));
        if (!vazio(d.entreguePor())) {
            s.append(" por ").append(limpo(d.entreguePor()));
        }
        s.append(".\n");
        return s.toString();
    }

    /** O registro da assinatura, impresso abaixo do documento. */
    public static String carimbo(String pessoa, String login, LocalDateTime quando, String ip, String hash) {
        return "Assinado eletronicamente por " + limpo(pessoa) + (vazio(login) ? "" : " (" + limpo(login) + ")") + " em "
                + quando.format(DATA_HORA_SEGUNDOS) + (vazio(ip) ? "" : ", a partir do IP " + ip)
                + ", com o próprio login no CO-TI.\nCódigo de verificação (SHA-256 do documento): " + hash;
    }

    public static String hash(String documento) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(documento.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** O documento continua o mesmo que foi gerado (ninguém mexeu no texto guardado). */
    public static boolean integro(String documento, String hash) {
        return documento != null && hash != null && MessageDigest.isEqual(
                hash(documento).getBytes(StandardCharsets.US_ASCII), hash.toLowerCase().getBytes(StandardCharsets.US_ASCII));
    }

    /** Erro no texto configurado pelo órgão, ou nulo. */
    public static String erroDoTexto(String texto) {
        if (texto == null || texto.isBlank()) {
            return null; // volta ao padrão
        }
        if (texto.strip().length() > TEXTO_MAXIMO) {
            return "O texto pode ter até " + TEXTO_MAXIMO + " caracteres";
        }
        return null;
    }

    private static void linha(StringBuilder s, String rotulo, String valor) {
        if (!vazio(valor)) {
            s.append(rotulo).append(": ").append(limpo(valor)).append('\n');
        }
    }

    /** Uma linha só: quebra de linha num nome não pode inventar um campo novo no documento. */
    private static String limpo(String v) {
        return v == null ? "" : v.replaceAll("[\\r\\n\\t]+", " ").strip();
    }

    private static boolean vazio(String v) {
        return v == null || v.isBlank();
    }

}
