package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Movimentações entre unidades: as trocas de unidade dos ativos registradas no histórico (pelo agente, quando a máquina
 * muda de rede; pelas faixas aplicadas; ou escolhidas à mão). Os ativos passam pelo mapper, então o escopo de unidade de
 * quem consulta vale como nas telas.
 */
@Service
public class MovimentacaoInventarioService {

    static final int DIAS_MAXIMO = 365;
    static final int LIMITE = 2_000;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private AuditoriaService auditoriaService;

    @Data
    public static class Movimentacao {
        private LocalDateTime quando;
        private Long ativoId;
        private String ativo;
        private String tipo;
        private String patrimonio;
        private String de;
        private String para;
        /** faixa (o agente viu a máquina em outra rede) | faixas_aplicadas | sem_faixa | manual */
        private String como;
        private String quem;
    }

    @Data
    public static class Resultado {
        private int dias;
        private List<Movimentacao> lista = new ArrayList<>();
        /** Passou do limite: só as mais recentes vieram */
        private boolean cortado;
    }

    /**
     * @param dias    período, contado para trás a partir de agora (1 a 365)
     * @param unidade nome da unidade para filtrar (a que saiu ou a que entrou), ou nulo
     */
    public Resultado listar(int dias, String unidade) {
        int d = Math.max(1, Math.min(DIAS_MAXIMO, dias));
        Resultado r = new Resultado();
        r.setDias(d);
        record Linha(long ativoId, LocalDateTime quando, String tipo, String antes, String depois, Long userId) {
        }
        List<Linha> linhas = jdbcTemplate.query("""
                SELECT ativo_id, quando, tipo, antes, depois, user_id FROM cmdb.historico
                WHERE deleted = 0 AND campo = 'dept_id' AND quando >= ? ORDER BY quando DESC, id DESC LIMIT ?
                """, (rs, i) -> {
            long u = rs.getLong("user_id");
            return new Linha(rs.getLong("ativo_id"), rs.getTimestamp("quando").toLocalDateTime(), rs.getString("tipo"),
                    rs.getString("antes"), rs.getString("depois"), rs.wasNull() ? null : u);
        }, Timestamp.valueOf(LocalDateTime.now().minusDays(d)), LIMITE + 1);
        if (linhas.size() > LIMITE) {
            r.setCortado(true);
            linhas = linhas.subList(0, LIMITE);
        }
        if (linhas.isEmpty()) {
            return r;
        }
        // só os ativos que quem consulta enxerga (o mapper aplica o escopo de unidade)
        Set<Long> ids = linhas.stream().map(Linha::ativoId).collect(Collectors.toSet());
        Map<Long, AtivoDO> ativos = cmdbAtivoMapper.selectByIds(ids).stream().collect(Collectors.toMap(AtivoDO::getId, a -> a));
        Set<Long> usuarios = linhas.stream().map(Linha::userId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> pessoas = usuarios.isEmpty() ? Map.of() : adminUserMapper.selectByIds(usuarios).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, AdminUserDO::getNickname));
        Map<Long, String> depts = unidadeRedeService.nomesDept();
        String filtro = unidade == null || unidade.isBlank() ? null : chave(unidade);
        for (Linha l : linhas) {
            AtivoDO a = ativos.get(l.ativoId());
            if (a == null) {
                continue;
            }
            Movimentacao m = new Movimentacao();
            m.setQuando(l.quando());
            m.setAtivoId(a.getId());
            m.setAtivo(a.getNome());
            m.setTipo(a.getTipo());
            m.setPatrimonio(a.getPatrimonio());
            m.setDe(limpo(UnidadeRedeService.textoDept(l.antes(), depts)));
            m.setPara(limpo(UnidadeRedeService.textoDept(l.depois(), depts)));
            m.setComo(como(l.tipo(), l.depois()));
            m.setQuem(l.userId() == null ? "Agente" : pessoas.getOrDefault(l.userId(), "#" + l.userId()));
            if (filtro != null && !chave(Objects.toString(m.getDe(), "")).contains(filtro)
                    && !chave(Objects.toString(m.getPara(), "")).contains(filtro)) {
                continue;
            }
            r.getLista().add(m);
        }
        return r;
    }

    static final Map<String, String> COMO = Map.of("faixa", "Faixa de IP (a máquina mudou de rede)",
            "faixas_aplicadas", "Faixas aplicadas", "sem_faixa", "Saiu das faixas", "manual", "Escolhida à mão");

    /** De onde veio a troca, pelo jeito que cada parte do sistema grava no histórico. */
    static String como(String tipo, String depois) {
        String d = Objects.toString(depois, "");
        if (d.startsWith("nenhuma")) {
            return "sem_faixa";
        }
        if ("campo".equals(tipo)) {
            return "faixa";
        }
        return d.contains("(pela faixa de IP)") ? "faixas_aplicadas" : "manual";
    }

    /** Tira o comentário que o histórico guarda junto do nome ("UBS X (pela faixa de IP)" → "UBS X"); vazio = sem unidade. */
    static String limpo(String s) {
        if (s == null || s.isBlank() || s.startsWith("nenhuma")) {
            return null;
        }
        return s.replace(" (pela faixa de IP)", "").trim();
    }

    private static String chave(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    public List<Planilha.Aba> exportar(int dias, String unidade, Long userId) {
        Resultado r = listar(dias, unidade);
        List<List<Object>> linhas = r.getLista().stream().<List<Object>>map(m -> Arrays.asList(m.getQuando(), m.getAtivo(), m.getPatrimonio(),
                Objects.toString(m.getDe(), "(sem unidade)"), Objects.toString(m.getPara(), "(sem unidade)"), COMO.get(m.getComo()), m.getQuem()))
                .collect(Collectors.toList());
        auditoriaService.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "inventario_movimentacoes", "linhas", linhas.size()));
        return List.of(new Planilha.Aba("Movimentações", List.of("Quando", "Ativo", "Patrimônio", "De", "Para", "Como", "Quem"), linhas));
    }

}
