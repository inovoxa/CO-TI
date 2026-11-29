package cn.iocoder.yudao.module.itsm.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Escolha do técnico quando o chamado chega a uma equipe com distribuição automática.
 *
 * <ul>
 *   <li>{@code rodizio}: o próximo da lista depois do último que recebeu;</li>
 *   <li>{@code menos_ocupado}: quem tem menos chamados abertos; no empate, a ordem do rodízio, para não cair sempre no
 *   mesmo.</li>
 * </ul>
 * {@code nenhuma} deixa o chamado só com a equipe, como antes.
 */
public final class Distribuicao {

    public static final String NENHUMA = "nenhuma", RODIZIO = "rodizio", MENOS_OCUPADO = "menos_ocupado";
    public static final Set<String> MODOS = Set.of(NENHUMA, RODIZIO, MENOS_OCUPADO);

    private Distribuicao() {
    }

    public static String rotulo(String modo) {
        return switch (modo == null ? NENHUMA : modo) {
            case RODIZIO -> "rodízio";
            case MENOS_OCUPADO -> "menos ocupado";
            default -> "nenhuma";
        };
    }

    /**
     * @param candidatos técnicos que podem receber (em qualquer ordem)
     * @param ultimo     quem recebeu o último chamado distribuído desta equipe (pode ser nulo ou não estar mais na lista)
     * @param abertos    chamados abertos de cada candidato (ausente = 0)
     * @return o escolhido, ou nulo quando não há candidato ou a equipe não distribui
     */
    public static Long escolher(String modo, List<Long> candidatos, Long ultimo, Map<Long, Long> abertos) {
        if (candidatos.isEmpty() || modo == null || NENHUMA.equals(modo)) {
            return null;
        }
        List<Long> ordem = rodizio(candidatos, ultimo);
        if (RODIZIO.equals(modo)) {
            return ordem.get(0);
        }
        // min mantém o primeiro em caso de empate: a ordem do rodízio desempata
        return ordem.stream().min(Comparator.comparingLong(id -> abertos.getOrDefault(id, 0L))).orElseThrow();
    }

    /** Candidatos em ordem de id, começando pelo primeiro depois de {@code ultimo} */
    static List<Long> rodizio(List<Long> candidatos, Long ultimo) {
        List<Long> ids = candidatos.stream().distinct().sorted().toList();
        int inicio = 0;
        if (ultimo != null) {
            while (inicio < ids.size() && ids.get(inicio) <= ultimo) {
                inicio++;
            }
            inicio %= ids.size();
        }
        List<Long> out = new ArrayList<>(ids.subList(inicio, ids.size()));
        out.addAll(ids.subList(0, inicio));
        return out;
    }

}
