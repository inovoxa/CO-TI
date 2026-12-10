package cn.iocoder.yudao.module.itsm.dominio;

import java.text.Normalizer;
import java.util.*;

/**
 * Problema em massa numa unidade: chamados da mesma unidade sobre o mesmo assunto. Mesmo assunto é a mesma categoria;
 * quando um dos dois está sem categoria, vale o título com palavras em comum.
 */
public final class Surto {

    private Surto() {
    }

    /** O que a regra precisa de cada chamado; {@code unidade} é a unidade do chamado (Unidades e endereços). */
    public record Chamado(Long id, Long unidade, Long categoriaId, String titulo) {
    }

    private static final Set<String> COMUNS = Set.of("para", "como", "esta", "estou", "está", "nao", "favor",
            "pois", "porque", "mais", "muito", "sobre", "minha", "meu", "nosso", "nossa", "todos", "todas", "desde",
            "hoje", "agora", "problema", "preciso", "ajuda", "urgente", "chamado", "consigo", "conseguimos", "funciona",
            "funcionando");

    /** Grupos de chamados parecidos de uma mesma unidade, só os que têm pelo menos {@code minimo} chamados. */
    public static List<List<Chamado>> agrupar(List<Chamado> chamados, int minimo) {
        List<Chamado> l = chamados.stream().filter(c -> c.unidade() != null).toList();
        int[] pai = new int[l.size()];
        for (int i = 0; i < pai.length; i++) {
            pai[i] = i;
        }
        List<Set<String>> palavras = l.stream().map(c -> palavras(c.titulo())).toList();
        for (int i = 0; i < l.size(); i++) {
            for (int j = i + 1; j < l.size(); j++) {
                if (parecidos(l.get(i), l.get(j), palavras.get(i), palavras.get(j))) {
                    pai[raiz(pai, i)] = raiz(pai, j);
                }
            }
        }
        Map<Integer, List<Chamado>> grupos = new LinkedHashMap<>();
        for (int i = 0; i < l.size(); i++) {
            grupos.computeIfAbsent(raiz(pai, i), k -> new ArrayList<>()).add(l.get(i));
        }
        return grupos.values().stream().filter(g -> g.size() >= Math.max(2, minimo)).toList();
    }

    static boolean parecidos(Chamado a, Chamado b, Set<String> pa, Set<String> pb) {
        if (!Objects.equals(a.unidade(), b.unidade())) {
            return false;
        }
        if (a.categoriaId() != null && b.categoriaId() != null) {
            return a.categoriaId().equals(b.categoriaId());
        }
        Set<String> comum = new HashSet<>(pa);
        comum.retainAll(pb);
        int menor = Math.min(pa.size(), pb.size());
        return !comum.isEmpty() && (comum.size() >= 2 || comum.size() * 2 >= menor);
    }

    /** Palavras que dizem o assunto: sem acento, minúsculas, de 4 letras ou mais e fora das comuns. */
    public static Set<String> palavras(String titulo) {
        if (titulo == null) {
            return Set.of();
        }
        String t = Normalizer.normalize(titulo.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        Set<String> r = new LinkedHashSet<>();
        for (String p : t.split("[^a-z0-9]+")) {
            if (p.length() >= 4 && !COMUNS.contains(p)) {
                r.add(p);
            }
        }
        return r;
    }

    private static int raiz(int[] pai, int i) {
        while (pai[i] != i) {
            pai[i] = pai[pai[i]];
            i = pai[i];
        }
        return i;
    }

}
