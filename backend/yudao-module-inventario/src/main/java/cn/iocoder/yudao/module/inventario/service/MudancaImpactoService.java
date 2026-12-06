package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImpactoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.MudancaImpactoVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ItilVOs;
import cn.iocoder.yudao.module.itsm.enums.MudancaStatus;
import cn.iocoder.yudao.module.itsm.service.ItilApoio;
import cn.iocoder.yudao.module.itsm.service.MudancaService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.MUDANCA_IMPACTO_INVALIDA;

/**
 * Mudança com itens afetados (mapa de impacto, etapa 3): os equipamentos em que a mudança mexe (cmdb.mudanca_ativo) e o
 * que fica sem rede por causa deles. Durante a janela prevista, com a mudança aberta, os monitores do CO-TI desses
 * equipamentos e dos afetados ficam em manutenção (o monitoramento pergunta em {@link #monitoresEmMudanca()}).
 */
@Service
@Slf4j
public class MudancaImpactoService {

    /** Equipamentos numa mudança: acima disso é melhor uma janela de manutenção da unidade inteira */
    static final int MAXIMO_EQUIPAMENTOS = 50;
    /** Quanto vale a lista "monitores em mudança agora" (o impacto de cada equipamento é uma consulta pesada) */
    private static final long CACHE_MS = 60_000;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ImpactoService impactoService;
    @Resource
    private MudancaService mudancaService;
    @Resource
    private ItilApoio itilApoio;
    @Resource
    private AuditoriaService auditoriaService;

    private volatile Map<Long, String> emMudanca = Map.of();
    private volatile long calculadoEm;

    /** Equipamentos da mudança e o impacto somado; confere se o usuário vê a mudança */
    public MudancaImpactoVOs.Resumo resumo(Long mudancaId, Long userId) {
        ItilVOs.Resp m = mudancaService.obter(mudancaId, userId);
        List<MudancaImpactoVOs.Equipamento> equipamentos = equipamentos(mudancaId);
        List<ImpactoVOs.Impacto> impactos = new ArrayList<>();
        for (MudancaImpactoVOs.Equipamento e : equipamentos) {
            impactos.add(impactoService.impacto(e.getAtivoId()));
        }
        MudancaImpactoVOs.Resumo r = combinar(equipamentos, impactos);
        r.setMudancaId(mudancaId);
        r.setInicioPrevisto(m.getInicioPrevisto());
        r.setFimPrevisto(m.getFimPrevisto());
        r.setSemManutencao(semManutencao(m.getStatus(), m.getInicioPrevisto(), m.getFimPrevisto(), LocalDateTime.now()));
        r.setEmJanela(emJanela(m.getStatus(), m.getInicioPrevisto(), m.getFimPrevisto(), LocalDateTime.now()));
        r.setPodeEditar(m.getAcoes() != null && m.getAcoes().contains("editar"));
        return r;
    }

    @Transactional(rollbackFor = Exception.class)
    public void incluir(MudancaImpactoVOs.IncluirReq req, Long userId) {
        exigirEdicao(req.getMudancaId(), userId);
        Map<String, Object> a = jdbcTemplate.queryForList("SELECT nome FROM cmdb.ativo WHERE id = ? AND deleted = 0", req.getAtivoId())
                .stream().findFirst().orElseThrow(() -> exception(MUDANCA_IMPACTO_INVALIDA, "o equipamento não existe no inventário"));
        Integer ja = jdbcTemplate.queryForObject("SELECT count(*) FROM cmdb.mudanca_ativo WHERE mudanca_id = ?", Integer.class, req.getMudancaId());
        if (ja != null && ja >= MAXIMO_EQUIPAMENTOS) {
            throw exception(MUDANCA_IMPACTO_INVALIDA, "o limite é de " + MAXIMO_EQUIPAMENTOS
                    + " equipamentos; para mais, use uma janela de manutenção da unidade em Monitoramento");
        }
        int n = jdbcTemplate.update("INSERT INTO cmdb.mudanca_ativo (mudanca_id, ativo_id, user_id) VALUES (?, ?, ?)"
                + " ON CONFLICT (mudanca_id, ativo_id) DO NOTHING", req.getMudancaId(), req.getAtivoId(), userId);
        if (n > 0) {
            itilApoio.registrar(ItilVOs.MUDANCA, req.getMudancaId(), userId, "Equipamento afetado", null, (String) a.get("nome"));
            calculadoEm = 0;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void tirar(Long mudancaId, Long ativoId, Long userId) {
        exigirEdicao(mudancaId, userId);
        String nome = jdbcTemplate.query("SELECT nome FROM cmdb.ativo WHERE id = ?", rs -> rs.next() ? rs.getString(1) : "#" + ativoId, ativoId);
        if (jdbcTemplate.update("DELETE FROM cmdb.mudanca_ativo WHERE mudanca_id = ? AND ativo_id = ?", mudancaId, ativoId) > 0) {
            itilApoio.registrar(ItilVOs.MUDANCA, mudancaId, userId, "Equipamento afetado", nome, null);
            calculadoEm = 0;
        }
    }

    /** Planilha da mudança: escolhidos, afetados, pessoas e monitores */
    public List<Planilha.Aba> exportar(Long mudancaId, Long userId) {
        MudancaImpactoVOs.Resumo r = resumo(mudancaId, userId);
        List<List<Object>> escolhidos = new ArrayList<>();
        for (MudancaImpactoVOs.Equipamento e : r.getEquipamentos()) {
            escolhidos.add(Arrays.asList(e.getNome(), ImpactoService.TIPOS.getOrDefault(e.getTipo(), e.getTipo()), e.getIp(),
                    e.getUnidade(), e.getIncluidoPor(), Planilha.dataHora(e.getIncluidoEm())));
        }
        List<List<Object>> afetados = new ArrayList<>();
        for (ImpactoVOs.Afetado f : r.getAfetados()) {
            afetados.add(Arrays.asList(f.getNome(), ImpactoService.TIPOS.getOrDefault(f.getTipo(), f.getTipo()), f.getIp(), f.getUsuario(),
                    f.getUnidade(), f.getPaiNome(), f.getPorta()));
        }
        List<List<Object>> pessoas = new ArrayList<>();
        for (ImpactoVOs.Pessoa p : r.getPessoas()) {
            pessoas.add(Arrays.asList(p.getNome(), p.getEquipamentos()));
        }
        List<List<Object>> monitores = new ArrayList<>();
        for (ImpactoVOs.Sistema s : r.getSistemas()) {
            monitores.add(Arrays.asList(s.getNome(), s.getAlvo(), s.getAtivoNome()));
        }
        auditoriaService.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "itsm_mudanca_impacto",
                "mudanca", mudancaId, "linhas", afetados.size()));
        return List.of(
                new Planilha.Aba("Equipamentos da mudança", List.of("Equipamento", "Tipo", "IP", "Unidade", "Incluído por", "Incluído em"), escolhidos),
                new Planilha.Aba("Ficam sem rede", List.of("Equipamento", "Tipo", "IP", "Usuário", "Unidade", "Ligado em", "Porta"), afetados),
                new Planilha.Aba("Pessoas", List.of("Pessoa", "Equipamentos afetados"), pessoas),
                new Planilha.Aba("Monitores em manutenção", List.of("Monitor", "Alvo", "Equipamento"), monitores));
    }

    /**
     * Monitores do CO-TI que estão em manutenção agora por causa de uma mudança (os dos equipamentos escolhidos e dos
     * afetados), com o título da mudança. Mudança aberta e dentro da janela prevista. Em cache de um minuto.
     */
    public Map<Long, String> monitoresEmMudanca() {
        if (System.currentTimeMillis() - calculadoEm < CACHE_MS) {
            return emMudanca;
        }
        Map<Long, String> r = new HashMap<>();
        try {
            LocalDateTime agora = LocalDateTime.now();
            Map<Long, String> porAtivo = new LinkedHashMap<>();
            jdbcTemplate.query("""
                    SELECT m.id, m.titulo, m.status, m.inicio_previsto, m.fim_previsto, ma.ativo_id
                    FROM itsm.mudanca m JOIN cmdb.mudanca_ativo ma ON ma.mudanca_id = m.id
                    WHERE m.deleted = 0 AND m.inicio_previsto <= ? AND m.fim_previsto >= ?
                    ORDER BY m.id""", rs -> {
                if (emJanela(rs.getInt(3), data(rs.getTimestamp(4)), data(rs.getTimestamp(5)), agora)) {
                    porAtivo.putIfAbsent(rs.getLong(6), "Mudança #" + rs.getLong(1) + ": " + rs.getString(2));
                }
            }, Timestamp.valueOf(agora), Timestamp.valueOf(agora));
            porAtivo.forEach((ativoId, titulo) -> {
                for (ImpactoVOs.Sistema s : impactoService.impacto(ativoId).getSistemas()) {
                    r.putIfAbsent(s.getMonitorId(), titulo);
                }
            });
        } catch (RuntimeException e) {
            // sem a lista nova, vale a anterior: uma falha aqui não pode soltar alertas no meio de uma troca
            log.warn("[monitoresEmMudanca] não deu para calcular: {}", e.getMessage());
            return emMudanca;
        }
        emMudanca = Map.copyOf(r);
        calculadoEm = System.currentTimeMillis();
        return emMudanca;
    }

    // ================================================================================================ regras

    /** A janela vale: mudança aberta (não aplicada nem encerrada) e agora entre o início e o fim previstos */
    static boolean emJanela(Integer status, LocalDateTime inicio, LocalDateTime fim, LocalDateTime agora) {
        return semManutencao(status, inicio, fim, agora) == null && !agora.isBefore(inicio) && !agora.isAfter(fim);
    }

    /** Por que os monitores não vão (ou não estão mais) em manutenção; null = vão entrar ou já estão */
    static String semManutencao(Integer status, LocalDateTime inicio, LocalDateTime fim, LocalDateTime agora) {
        if (inicio == null || fim == null) {
            return "Preencha o início e o fim previstos da mudança para os monitores entrarem em manutenção durante a janela.";
        }
        if (!fim.isAfter(inicio)) {
            return "O fim previsto é antes do início: corrija a janela da mudança.";
        }
        MudancaStatus s;
        try {
            s = status == null ? null : MudancaStatus.de(status);
        } catch (IllegalArgumentException e) {
            s = null;
        }
        if (s == null || !s.aberta()) {
            return "A mudança está " + (s == null ? "sem situação" : s.getRotulo().toLowerCase(Locale.ROOT))
                    + ": os monitores não entram em manutenção.";
        }
        if (agora.isAfter(fim)) {
            return "A janela prevista já terminou.";
        }
        return null;
    }

    /** Soma o impacto de cada equipamento escolhido, sem repetir ninguém e sem contar os escolhidos como afetados */
    static MudancaImpactoVOs.Resumo combinar(List<MudancaImpactoVOs.Equipamento> equipamentos, List<ImpactoVOs.Impacto> impactos) {
        MudancaImpactoVOs.Resumo r = new MudancaImpactoVOs.Resumo();
        r.setEquipamentos(equipamentos);
        Set<Long> escolhidos = new HashSet<>();
        equipamentos.forEach(e -> escolhidos.add(e.getAtivoId()));
        Map<Long, ImpactoVOs.Afetado> afetados = new LinkedHashMap<>();
        Map<Long, ImpactoVOs.Sistema> sistemas = new LinkedHashMap<>();
        boolean semDados = !impactos.isEmpty();
        for (ImpactoVOs.Impacto i : impactos) {
            for (ImpactoVOs.Afetado f : i.getAfetados()) {
                if (escolhidos.contains(f.getAtivoId())) {
                    continue;
                }
                ImpactoVOs.Afetado ja = afetados.get(f.getAtivoId());
                if (ja == null || (f.getNivel() != null && ja.getNivel() != null && f.getNivel() < ja.getNivel())) {
                    afetados.put(f.getAtivoId(), f);
                }
            }
            i.getSistemas().forEach(s -> sistemas.putIfAbsent(s.getMonitorId(), s));
            if (Boolean.TRUE.equals(i.getCortado())) {
                r.setCortado(true);
            }
            semDados &= Boolean.TRUE.equals(i.getSemDados());
            if (i.getAtualizadoEm() != null && (r.getAtualizadoEm() == null || i.getAtualizadoEm().isAfter(r.getAtualizadoEm()))) {
                r.setAtualizadoEm(i.getAtualizadoEm());
            }
        }
        r.setSemDados(semDados);
        List<ImpactoVOs.Afetado> lista = new ArrayList<>(afetados.values());
        lista.sort(Comparator.comparing((ImpactoVOs.Afetado f) -> f.getNivel() == null ? 99 : f.getNivel())
                .thenComparing(f -> f.getNome() == null ? "" : f.getNome().toLowerCase(Locale.ROOT)));
        r.setAfetados(lista);
        Map<Long, ImpactoVOs.Pessoa> pessoas = new LinkedHashMap<>();
        Map<String, Integer> porUnidade = new TreeMap<>();
        for (ImpactoVOs.Afetado f : lista) {
            r.getPorTipo().merge(f.getTipo(), 1, Integer::sum);
            porUnidade.merge(f.getUnidade() == null ? "Sem unidade" : f.getUnidade(), 1, Integer::sum);
            if (f.getUsuarioId() != null) {
                ImpactoVOs.Pessoa p = pessoas.computeIfAbsent(f.getUsuarioId(), id -> {
                    ImpactoVOs.Pessoa n = new ImpactoVOs.Pessoa();
                    n.setUsuarioId(id);
                    n.setNome(f.getUsuario());
                    n.setEquipamentos(0);
                    return n;
                });
                p.setEquipamentos(p.getEquipamentos() + 1);
            }
        }
        r.getPessoas().addAll(pessoas.values());
        r.getPessoas().sort(Comparator.comparing(p -> p.getNome() == null ? "" : p.getNome().toLowerCase(Locale.ROOT)));
        porUnidade.forEach((nome, n) -> {
            ImpactoVOs.Unidade u = new ImpactoVOs.Unidade();
            u.setNome(nome);
            u.setEquipamentos(n);
            r.getUnidades().add(u);
        });
        r.getUnidades().sort(Comparator.comparing(ImpactoVOs.Unidade::getEquipamentos).reversed());
        r.setSistemas(new ArrayList<>(sistemas.values()));
        return r;
    }

    // ================================================================================================ apoio

    private void exigirEdicao(Long mudancaId, Long userId) {
        ItilVOs.Resp m = mudancaService.obter(mudancaId, userId);
        if (m.getAcoes() == null || !m.getAcoes().contains("editar")) {
            throw exception(MUDANCA_IMPACTO_INVALIDA, "a mudança está encerrada ou você não pode editá-la");
        }
    }

    private List<MudancaImpactoVOs.Equipamento> equipamentos(Long mudancaId) {
        return jdbcTemplate.query("""
                SELECT a.id, a.nome, a.tipo, a.ip, """ + AtivoService.unidadeSql("a.dept_id") + """
                 AS unidade, coalesce(u.nickname, u.username) AS por, ma.criado_em
                FROM cmdb.mudanca_ativo ma JOIN cmdb.ativo a ON a.id = ma.ativo_id AND a.deleted = 0
                LEFT JOIN system_users u ON u.id = ma.user_id
                WHERE ma.mudanca_id = ? ORDER BY lower(a.nome)""", (rs, i) -> {
            MudancaImpactoVOs.Equipamento e = new MudancaImpactoVOs.Equipamento();
            e.setAtivoId(rs.getLong("id"));
            e.setNome(rs.getString("nome"));
            e.setTipo(rs.getString("tipo"));
            e.setIp(rs.getString("ip"));
            e.setUnidade(rs.getString("unidade"));
            e.setIncluidoPor(rs.getString("por"));
            e.setIncluidoEm(data(rs.getTimestamp("criado_em")));
            return e;
        }, mudancaId);
    }

    private static LocalDateTime data(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

}
