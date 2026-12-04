package cn.iocoder.yudao.module.inventario.dominio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Regras de software desatualizado, sem banco: se o nome do software casa com a regra e se a versão instalada é problema.
 *
 * <ul>
 *   <li><b>minima</b>: versão abaixo da mínima;</li>
 *   <li><b>recente</b>: versão principal (o primeiro número) atrás da mais recente vista no parque por mais que a tolerância;</li>
 *   <li><b>sem_suporte</b>: qualquer instalação;</li>
 *   <li><b>suspeito</b>: qualquer instalação, tratada à parte (ativador pirata, programa indesejado, acesso remoto não
 *   autorizado).</li>
 * </ul>
 * Versão que não começa por número não é avaliada nas duas primeiras (sem como comparar, sem alarme falso).
 */
public final class SoftwareDesatualizado {

    public static final String MINIMA = "minima";
    public static final String RECENTE = "recente";
    public static final String SEM_SUPORTE = "sem_suporte";
    /** Suspeito ou não autorizado: qualquer instalação, com alerta próprio */
    public static final String SUSPEITO = "suspeito";
    public static final List<String> TIPOS = List.of(MINIMA, RECENTE, SEM_SUPORTE, SUSPEITO);

    /** O que a instalação é diante da regra */
    public static final String DESATUALIZADO = "desatualizado";

    private static final Pattern NUMEROS = Pattern.compile("^\\s*v?(\\d{1,9}(?:\\.\\d{1,9}){0,6})");

    private SoftwareDesatualizado() {
    }

    /** A regra já preparada: palavras do padrão e do que exclui. */
    public record Regra(Long id, String tipo, List<String> padrao, List<String> excluir, String versaoMinima, int tolerancia) {

        public static Regra de(Long id, String tipo, String padrao, String excluir, String versaoMinima, Integer tolerancia) {
            return new Regra(id, tipo, palavras(padrao), palavras(excluir), versaoMinima, tolerancia == null ? 0 : tolerancia);
        }

        /** Todas as palavras do padrão aparecem no nome e nenhuma das de excluir. */
        public boolean casa(String nomeSoftware) {
            if (padrao.isEmpty()) {
                return false;
            }
            List<String> nome = palavras(nomeSoftware);
            return padrao.stream().allMatch(p -> nome.stream().anyMatch(n -> igual(p, n)))
                    && excluir.stream().noneMatch(p -> nome.stream().anyMatch(n -> igual(p, n)));
        }

        /** Alguma palavra de excluir aparece na versão (o OCS informa "128.3 ESR" com o nome só "Mozilla Firefox"). */
        public boolean excluiVersao(String versao) {
            List<String> v = palavras(versao);
            return excluir.stream().anyMatch(p -> v.stream().anyMatch(n -> igual(p, n)));
        }
    }

    /**
     * A situação da instalação: {@link #DESATUALIZADO}, {@link #SEM_SUPORTE}, {@link #SUSPEITO} ou nulo (em dia ou sem
     * como comparar).
     *
     * @param maisRecente a maior versão desta regra no parque (só para o tipo recente)
     */
    public static String situacao(Regra r, String versao, String maisRecente) {
        if (r.excluiVersao(versao)) {
            return null;
        }
        return switch (r.tipo()) {
            case SEM_SUPORTE -> SEM_SUPORTE;
            case SUSPEITO -> SUSPEITO;
            case MINIMA -> {
                int[] v = numeros(versao), m = numeros(r.versaoMinima());
                yield v != null && m != null && comparar(v, m) < 0 ? DESATUALIZADO : null;
            }
            case RECENTE -> {
                int[] v = numeros(versao), m = numeros(maisRecente);
                yield v != null && m != null && m[0] - v[0] > r.tolerancia() ? DESATUALIZADO : null;
            }
            default -> null;
        };
    }

    /** A maior das versões (as que não começam por número ficam de fora), ou nulo. */
    public static String maior(Iterable<String> versoes) {
        String melhor = null;
        int[] m = null;
        for (String v : versoes) {
            int[] n = numeros(v);
            if (n != null && (m == null || comparar(n, m) > 0)) {
                m = n;
                melhor = v.strip();
            }
        }
        return melhor;
    }

    /** A menor das versões, a que mais precisa de atenção (sem número, a primeira), ou nulo. */
    public static String menor(List<String> versoes) {
        String pior = null;
        int[] p = null;
        for (String v : versoes) {
            int[] n = numeros(v);
            if (pior == null || (n != null && (p == null || comparar(n, p) < 0))) {
                pior = v;
                p = n;
            }
        }
        return pior;
    }

    /** Os números do começo da versão ("131.0.6778.86" → 131, 0, 6778, 86), ou nulo. */
    public static int[] numeros(String versao) {
        if (versao == null) {
            return null;
        }
        Matcher m = NUMEROS.matcher(versao);
        if (!m.find()) {
            return null;
        }
        return Arrays.stream(m.group(1).split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    /** Compara número a número; o que falta conta como zero ("8.0" = "8"). */
    public static int comparar(int[] a, int[] b) {
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    /** Erro na regra, ou nulo. */
    public static String erro(String nome, String tipo, String padrao, String versaoMinima, Integer tolerancia) {
        if (nome == null || nome.isBlank()) {
            return "Informe o nome";
        }
        if (!TIPOS.contains(tipo)) {
            return "Tipo de regra inválido";
        }
        if (palavras(padrao).isEmpty()) {
            return "Informe as palavras do nome do software";
        }
        if (MINIMA.equals(tipo) && numeros(versaoMinima) == null) {
            return "Informe a versão mínima começando por número (ex.: 24.08)";
        }
        if (RECENTE.equals(tipo) && (tolerancia == null || tolerancia < 0 || tolerancia > 20)) {
            return "A tolerância vai de 0 a 20 versões";
        }
        return null;
    }

    /** Palavras sem acento e sem caixa; o ponto fica dentro de números ("2.7.18"). */
    public static List<String> palavras(String s) {
        List<String> l = new ArrayList<>();
        if (s == null) {
            return l;
        }
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9.]+", " ");
        for (String p : t.split(" ")) {
            String x = p.replaceAll("^\\.+|\\.+$", "");
            if (!x.isEmpty()) {
                l.add(x);
            }
        }
        return l;
    }

    /** "2.7" casa com "2.7" e com "2.7.18"; palavra casa com a palavra inteira. */
    private static boolean igual(String padrao, String palavra) {
        return palavra.equals(padrao) || (Character.isDigit(padrao.charAt(0)) && palavra.startsWith(padrao + "."));
    }

}
