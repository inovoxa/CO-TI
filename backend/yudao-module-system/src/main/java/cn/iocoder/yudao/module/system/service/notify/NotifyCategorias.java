package cn.iocoder.yudao.module.system.service.notify;

import java.util.List;

/**
 * Categorias das notificações do sino, pelo prefixo do código do modelo (coti_chamado_*, coti_monitor_*...). Um modelo
 * novo cai na categoria do prefixo; sem prefixo conhecido, em "Outros".
 */
public final class NotifyCategorias {

    public record Categoria(String id, String nome, String icone, List<String> prefixos) {
    }

    public static final String OUTROS = "outros";

    public static final List<Categoria> TODAS = List.of(
            new Categoria("servicedesk", "Service Desk", "ep:headset", List.of("coti_chamado_", "coti_execucao_ad_")),
            new Categoria("monitoramento", "Monitoramento", "ep:monitor", List.of("coti_monitor_", "coti_infra_")),
            new Categoria("inventario", "Inventário", "ep:box", List.of("coti_termo_", "coti_inventario_", "coti_estoque_")),
            new Categoria("agenda", "Agenda", "ep:calendar", List.of("coti_agenda_")),
            new Categoria(OUTROS, "Outros", "ep:bell", List.of()));

    private NotifyCategorias() {
    }

    /** Categoria do modelo de notificação */
    public static String de(String templateCode) {
        String c = templateCode == null ? "" : templateCode;
        return TODAS.stream().filter(k -> k.prefixos().stream().anyMatch(c::startsWith)).map(Categoria::id)
                .findFirst().orElse(OUTROS);
    }

    public static Categoria porId(String id) {
        return TODAS.stream().filter(k -> k.id().equals(id)).findFirst().orElse(null);
    }

    /** Prefixos de todas as categorias, menos "Outros" (que é o que não casa com nenhum) */
    public static List<String> prefixosConhecidos() {
        return TODAS.stream().flatMap(k -> k.prefixos().stream()).toList();
    }

}
