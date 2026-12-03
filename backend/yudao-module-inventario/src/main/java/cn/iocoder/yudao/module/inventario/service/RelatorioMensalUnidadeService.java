package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.itsm.service.email.NotificacaoEmailService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;

/**
 * Relatório mensal por unidade, por e-mail (modelo "relatorio-unidade" em Configurações de e-mail): no dia 1, o mês
 * anterior de cada unidade ativa vai para o responsável do departamento da unidade. Chamados e disponibilidade são do
 * mês; computadores e renovação são de hoje. Sem responsável cadastrado, a unidade não recebe. É uma rotina do sistema
 * (sem escopo de quem consulta).
 */
@Slf4j
@Service
public class RelatorioMensalUnidadeService {

    static final String EVENTO = "relatorio-unidade";
    private static final Locale PT = Locale.forLanguageTag("pt-BR");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private RenovacaoInventarioService renovacaoInventarioService;
    @Resource
    private NotificacaoEmailService notificacaoEmailService;

    record Unidade(long id, long deptId, String nome, Long responsavel) {
    }

    /** Números de uma unidade num mês, já no texto do e-mail. */
    record Numeros(long abertos, long solucionados, long slaNoPrazo, long slaComPrazo, long emAberto,
                   long horasNoAr, long horasFora, long computadores, long semSuporte) {
    }

    /** Todas as unidades ativas com responsável: o mês anterior a {@code hoje}. @return quantos e-mails entraram na fila */
    @DataPermission(enable = false)
    public int enviarMesAnterior(LocalDate hoje) {
        YearMonth mes = YearMonth.from(hoje).minusMonths(1);
        int n = 0;
        for (Unidade u : unidades()) {
            if (u.responsavel() == null) {
                continue;
            }
            try {
                n += notificacaoEmailService.avisar(EVENTO, List.of(u.responsavel()), valores(u, mes), link(u));
            } catch (RuntimeException e) {
                log.warn("[enviarMesAnterior][unidade {}: {}]", u.nome(), e.getMessage());
            }
        }
        log.info("[enviarMesAnterior][{}: {} e-mail(s) na fila]", mes, n);
        return n;
    }

    /** O relatório de uma unidade (o mês anterior), só para quem pediu: para conferir antes de ligar o envio. */
    @DataPermission(enable = false)
    public int testar(long deptId, Long userId) {
        Unidade u = unidades().stream().filter(x -> x.deptId() == deptId).findFirst().orElse(null);
        if (u == null) {
            return 0;
        }
        return notificacaoEmailService.avisarTeste(EVENTO, userId, valores(u, YearMonth.now().minusMonths(1)), link(u));
    }

    private static String link(Unidade u) {
        return "/inventario/ativos?painel=" + u.deptId();
    }

    List<Unidade> unidades() {
        return jdbcTemplate.query("""
                SELECT u.id, u.dept_id, u.name, d.leader_user_id FROM monitor_unit u
                JOIN system_dept d ON d.id = u.dept_id AND d.deleted = 0
                WHERE u.deleted = 0 AND u.status = 0 ORDER BY u.name
                """, (rs, i) -> {
            long l = rs.getLong("leader_user_id");
            return new Unidade(rs.getLong("id"), rs.getLong("dept_id"), rs.getString("name"), rs.wasNull() ? null : l);
        });
    }

    Map<String, String> valores(Unidade u, YearMonth mes) {
        return texto(u.nome(), mes, numeros(u, mes), renovacaoInventarioService.planejar(u.deptId()));
    }

    /** Variáveis do modelo (texto puro: o modelo escapa). */
    static Map<String, String> texto(String unidade, YearMonth mes, Numeros n, RenovacaoInventarioService.Resultado r) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("unidade.nome", unidade);
        String nomeMes = mes.getMonth().getDisplayName(TextStyle.FULL, PT);
        v.put("mes", nomeMes + " de " + mes.getYear());
        v.put("chamados.abertos", String.valueOf(n.abertos()));
        v.put("chamados.solucionados", String.valueOf(n.solucionados()));
        v.put("chamados.sla", n.slaComPrazo() == 0 ? "sem chamados com prazo solucionados no mês"
                : pct(n.slaNoPrazo(), n.slaComPrazo()) + " (" + n.slaNoPrazo() + " de " + n.slaComPrazo() + ")");
        v.put("chamados.em_aberto", String.valueOf(n.emAberto()));
        long horas = n.horasNoAr() + n.horasFora();
        v.put("links.disponibilidade", horas == 0 ? "sem link principal monitorado" : pct(n.horasNoAr(), horas));
        v.put("links.horas_fora", String.valueOf(n.horasFora()));
        v.put("computadores.em_uso", String.valueOf(n.computadores()));
        v.put("computadores.sem_suporte", String.valueOf(n.semSuporte()));
        v.put("renovacao.substituir", String.valueOf(r == null ? 0 : r.getSubstituir()));
        v.put("renovacao.melhorar", String.valueOf(r == null ? 0 : r.getMelhorar()));
        return v;
    }

    static String pct(long parte, long total) {
        return String.format(PT, "%.1f%%", 100.0 * parte / total);
    }

    /** Chamados e link do mês e computadores de hoje, somando os subsetores (o que tem a unidade "mãe" nela). */
    Numeros numeros(Unidade u, YearMonth mes) {
        Set<Long> todos = new HashSet<>(jdbcTemplate.queryForList("SELECT id FROM system_dept WHERE deleted = 0", Long.class));
        Long[] depts = unidadeRedeService.deptDaUnidade(todos).entrySet().stream()
                .filter(e -> e.getValue() == u.deptId()).map(Map.Entry::getKey).toArray(Long[]::new);
        Timestamp de = Timestamp.valueOf(mes.atDay(1).atStartOfDay());
        Timestamp ate = Timestamp.valueOf(mes.plusMonths(1).atDay(1).atStartOfDay());
        long[] c = new long[5];
        jdbcTemplate.query("""
                SELECT count(*) FILTER (WHERE aberto_em >= ? AND aberto_em < ?) AS abertos,
                       count(*) FILTER (WHERE solucionado_em >= ? AND solucionado_em < ?) AS solucionados,
                       count(*) FILTER (WHERE solucionado_em >= ? AND solucionado_em < ? AND prazo_solucao IS NOT NULL
                                        AND solucionado_em <= prazo_solucao) AS no_prazo,
                       count(*) FILTER (WHERE solucionado_em >= ? AND solucionado_em < ? AND prazo_solucao IS NOT NULL) AS com_prazo,
                       count(*) FILTER (WHERE status BETWEEN 1 AND 4) AS em_aberto
                FROM itsm.chamado WHERE deleted = 0 AND dept_id = ANY (?)
                """, ps -> {
            for (int i = 0; i < 4; i++) {
                ps.setTimestamp(1 + i * 2, de);
                ps.setTimestamp(2 + i * 2, ate);
            }
            ps.setArray(9, ps.getConnection().createArrayOf("bigint", depts));
        }, (RowCallbackHandler) rs -> {
            c[0] = rs.getLong("abertos");
            c[1] = rs.getLong("solucionados");
            c[2] = rs.getLong("no_prazo");
            c[3] = rs.getLong("com_prazo");
            c[4] = rs.getLong("em_aberto");
        });
        long[] h = new long[2];
        jdbcTemplate.query("""
                SELECT count(*) FILTER (WHERE b.no_ar > 0 AND b.fora = 0) AS no_ar, count(*) FILTER (WHERE b.fora > 0) AS fora
                FROM monitor.batida_hora b JOIN monitor.monitor m ON m.id = b.monitor_id
                WHERE m.deleted = 0 AND m.papel = 'principal' AND m.unidade_id = ? AND b.hora >= ? AND b.hora < ?
                """, (RowCallbackHandler) rs -> {
            h[0] = rs.getLong("no_ar");
            h[1] = rs.getLong("fora");
        }, u.id(), de, ate);
        long[] a = new long[2];
        jdbcTemplate.query("""
                SELECT count(*) AS computadores, count(*) FILTER (WHERE so_sem_suporte) AS sem_suporte FROM cmdb.ativo
                WHERE deleted = 0 AND situacao = 'em_uso' AND tipo IN ('desktop', 'notebook') AND dept_id = ANY (?)
                """, ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", depts)), (RowCallbackHandler) rs -> {
            a[0] = rs.getLong("computadores");
            a[1] = rs.getLong("sem_suporte");
        });
        return new Numeros(c[0], c[1], c[2], c[3], c[4], h[0], h[1], a[0], a[1]);
    }

}
