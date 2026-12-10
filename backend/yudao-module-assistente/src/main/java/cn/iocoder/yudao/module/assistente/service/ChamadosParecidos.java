package cn.iocoder.yudao.module.assistente.service;

import cn.iocoder.yudao.module.itsm.dominio.Surto;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Acha, entre chamados já resolvidos, os que tratam do mesmo assunto de um chamado novo: palavras do título em comum
 * (pelo começo delas, para "imprime" e "impressora" juntarem) e, de desempate, a mesma categoria.
 */
final class ChamadosParecidos {

    /** Letras que contam de cada palavra */
    static final int RAIZ = 5;

    private ChamadosParecidos() {
    }

    record Candidato(Long id, String titulo, Long categoriaId, LocalDateTime solucionadoEm) {
    }

    static Set<String> raizes(String texto) {
        Set<String> r = new LinkedHashSet<>();
        for (String p : Surto.palavras(texto)) {
            r.add(p.length() > RAIZ ? p.substring(0, RAIZ) : p);
        }
        return r;
    }

    /**
     * Os mais parecidos primeiro (mais palavras em comum; depois mesma categoria; depois o mais recente).
     * Passa quem tem 2 palavras em comum, ou 1 quando o título novo só tem 1 ou 2 palavras e a categoria é a mesma.
     */
    static List<Candidato> melhores(String titulo, Long categoriaId, List<Candidato> candidatos, int limite) {
        Set<String> meu = raizes(titulo);
        if (meu.isEmpty()) {
            return List.of();
        }
        record Pontos(Candidato c, int comuns, boolean mesmaCategoria) {
        }
        List<Pontos> l = new ArrayList<>();
        for (Candidato c : candidatos) {
            Set<String> outro = raizes(c.titulo());
            int comuns = (int) outro.stream().filter(meu::contains).count();
            boolean mesma = categoriaId != null && categoriaId.equals(c.categoriaId());
            if (comuns >= 2 || (comuns == 1 && mesma && meu.size() <= 2)) {
                l.add(new Pontos(c, comuns, mesma));
            }
        }
        l.sort(Comparator.comparingInt(Pontos::comuns).reversed()
                .thenComparing(Pontos::mesmaCategoria, Comparator.reverseOrder())
                .thenComparing(p -> p.c().solucionadoEm(), Comparator.nullsLast(Comparator.reverseOrder())));
        return l.stream().limit(limite).map(Pontos::c).toList();
    }

}
