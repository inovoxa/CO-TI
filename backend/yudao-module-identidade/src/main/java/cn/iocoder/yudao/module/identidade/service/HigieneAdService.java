package cn.iocoder.yudao.module.identidade.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.ad.AdContaUso;
import cn.iocoder.yudao.module.identidade.ad.AdDiretorio;
import cn.iocoder.yudao.module.system.service.retencao.AvisoInfraService;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Higiene do AD: uma varredura (só leitura no AD) guarda o uso de cada conta em identidade.ad_conta, e o resultado
 * aponta o que a auditoria costuma cobrar. Nada é alterado no AD: as correções continuam com a equipe, no AD.
 * <ul>
 *   <li><b>sem_uso</b>: conta ativa sem login há mais de N dias (ou nunca usada, criada há mais de 30 dias);</li>
 *   <li><b>desativado_no_coti</b>: a pessoa está desativada no CO-TI, mas a conta continua ativa no AD;</li>
 *   <li><b>senha_nunca_expira</b>: conta ativa com "a senha nunca expira";</li>
 *   <li><b>senha_antiga</b>: senha sem troca há mais de N dias (fora as que nunca expiram, que já aparecem acima);</li>
 *   <li><b>privilegiada</b>: conta ativa protegida como administrativa (adminCount) ou membro de grupo de administradores.</li>
 * </ul>
 * O último login vem do lastLogonTimestamp, que o AD replica com até 14 dias de atraso: por isso o mínimo é 30 dias.
 */
@Slf4j
@Service
public class HigieneAdService {

    public static final String SEM_USO = "sem_uso";
    public static final String DESATIVADO_NO_COTI = "desativado_no_coti";
    public static final String SENHA_NUNCA_EXPIRA = "senha_nunca_expira";
    public static final String SENHA_ANTIGA = "senha_antiga";
    public static final String PRIVILEGIADA = "privilegiada";
    public static final Map<String, String> ROTULOS = new LinkedHashMap<>();

    static {
        ROTULOS.put(DESATIVADO_NO_COTI, "Desativada no CO-TI, ativa no AD");
        ROTULOS.put(SEM_USO, "Sem uso");
        ROTULOS.put(PRIVILEGIADA, "Privilegiada (administradores)");
        ROTULOS.put(SENHA_NUNCA_EXPIRA, "Senha nunca expira");
        ROTULOS.put(SENHA_ANTIGA, "Senha antiga");
    }

    static final int DIAS_MINIMO = 30;
    static final int DIAS_NUNCA_USADA = 30;
    static final int LIMITE_NA_TELA = 500;

    private final ReentrantLock emAndamento = new ReentrantLock();

    @Resource
    private AdConfiguracaoService configuracao;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private TransactionTemplate transactionTemplate;
    @Resource
    private AuditoriaService auditoria;
    @Resource
    private AvisoInfraService avisoInfra;

    /** Uma conta da última varredura, com a pessoa do CO-TI ligada a ela (se houver) e os achados. */
    @Data
    public static class Conta {
        private String login;
        private String nome;
        private String dn;
        private String descricao;
        private boolean ativa;
        private boolean bloqueada;
        private boolean senhaNuncaExpira;
        private boolean privilegiada;
        private String gruposPrivilegiados;
        private LocalDateTime ultimoLogin;
        private LocalDateTime senhaTrocadaEm;
        private LocalDateTime criadaEm;
        private Long pessoaId;
        private String pessoa;
        /** 0 = ativa, 1 = desativada no CO-TI; nulo sem vínculo */
        private Integer statusNoCoti;
        private List<String> achados = new ArrayList<>();
    }

    @Data
    public static class Resultado {
        private boolean adLigado;
        private LocalDateTime ultimaVarredura;
        private int contas;
        private int ativas;
        private int diasSemLogin;
        private int diasSenha;
        /** achado → quantidade */
        private Map<String, Integer> contagens = new LinkedHashMap<>();
        /** As contas com algum achado (até 500; a planilha leva todas) */
        private List<Conta> lista = new ArrayList<>();
        private boolean cortado;
        /** Todas as contas com achado, para a planilha (não vai para a tela) */
        @com.fasterxml.jackson.annotation.JsonIgnore
        private List<Conta> todas = new ArrayList<>();
    }

    // ======================================================================================= varredura

    /** Lê todas as contas do AD e refaz a tabela. @return quantas contas foram lidas */
    public int varrer(Long userId) {
        AdDiretorio diretorio = configuracao.diretorio().orElseThrow(() -> new IllegalStateException("O AD está desligado"));
        if (!emAndamento.tryLock()) {
            throw new IllegalStateException("Já há uma varredura do AD em andamento");
        }
        try {
            List<AdContaUso> contas = new ArrayList<>();
            // a leitura vem toda antes de mexer na tabela: uma falha no meio não apaga a varredura anterior
            diretorio.listarUso(contas::add);
            LocalDateTime agora = LocalDateTime.now();
            transactionTemplate.executeWithoutResult(s -> {
                jdbcTemplate.update("DELETE FROM identidade.ad_conta");
                jdbcTemplate.batchUpdate("""
                        INSERT INTO identidade.ad_conta (guid, login, nome, dn, descricao, ativa, bloqueada, senha_nunca_expira, privilegiada,
                            grupos_privilegiados, ultimo_login, senha_trocada_em, criada_em, expira_em, lida_em)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (guid) DO NOTHING
                        """, contas.stream().map(c -> new Object[]{c.getGuid(), c.getLogin(), cortar(c.getNome(), 256), cortar(c.getDn(), 1024),
                        cortar(c.getDescricao(), 1024), c.isAtiva(), c.isBloqueada(), c.isSenhaNuncaExpira(), c.isPrivilegiada(),
                        c.getGruposPrivilegiados().isEmpty() ? null : cortar(String.join(", ", c.getGruposPrivilegiados()), 1000),
                        ts(c.getUltimoLogin()), ts(c.getSenhaTrocadaEm()), ts(c.getCriadaEm()), ts(c.getExpiraEm()), ts(agora)}).toList());
            });
            if (userId != null) {
                auditoria.registrar("identidade.higiene_ad_varrida", userId, null, Map.of("contas", contas.size()));
            }
            log.info("[varrer][higiene do AD: {} contas lidas]", contas.size());
            return contas.size();
        } finally {
            emAndamento.unlock();
        }
    }

    /** Depois da varredura do dia: avisa no sino o que é mais grave (pessoa desativada com a conta ativa no AD). */
    public void avisar() {
        Resultado r = resultado(90, 180);
        int n = r.getContagens().getOrDefault(DESATIVADO_NO_COTI, 0);
        if (n > 0) {
            avisoInfra.avisar("higiene-ad-desativados", n + " pessoa(s) desativada(s) no CO-TI continuam com a conta ativa no AD."
                    + " Veja em Infraestrutura → Higiene do AD e desative no AD as que já saíram.");
        }
    }

    // ======================================================================================= resultado

    public Resultado resultado(int diasSemLogin, int diasSenha) {
        int dSemLogin = Math.max(DIAS_MINIMO, diasSemLogin);
        int dSenha = Math.max(DIAS_MINIMO, diasSenha);
        Resultado r = new Resultado();
        r.setAdLigado(configuracao.atual().isHabilitado());
        r.setDiasSemLogin(dSemLogin);
        r.setDiasSenha(dSenha);
        ROTULOS.keySet().forEach(k -> r.getContagens().put(k, 0));
        LocalDateTime agora = LocalDateTime.now();
        List<Conta> comAchado = new ArrayList<>();
        int[] totais = {0, 0};
        LocalDateTime[] ultima = {null};
        jdbcTemplate.query("""
                SELECT c.*, v.user_id, u.nickname, u.status FROM identidade.ad_conta c
                LEFT JOIN identidade.vinculo_ad v ON v.guid = c.guid AND v.deleted = 0
                LEFT JOIN system_users u ON u.id = v.user_id AND u.deleted = 0
                ORDER BY lower(c.login)
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            Conta c = new Conta();
            c.setLogin(rs.getString("login"));
            c.setNome(rs.getString("nome"));
            c.setDn(rs.getString("dn"));
            c.setDescricao(rs.getString("descricao"));
            c.setAtiva(rs.getBoolean("ativa"));
            c.setBloqueada(rs.getBoolean("bloqueada"));
            c.setSenhaNuncaExpira(rs.getBoolean("senha_nunca_expira"));
            c.setPrivilegiada(rs.getBoolean("privilegiada"));
            c.setGruposPrivilegiados(rs.getString("grupos_privilegiados"));
            c.setUltimoLogin(data(rs.getTimestamp("ultimo_login")));
            c.setSenhaTrocadaEm(data(rs.getTimestamp("senha_trocada_em")));
            c.setCriadaEm(data(rs.getTimestamp("criada_em")));
            long uid = rs.getLong("user_id");
            c.setPessoaId(rs.wasNull() ? null : uid);
            c.setPessoa(rs.getString("nickname"));
            int st = rs.getInt("status");
            c.setStatusNoCoti(rs.wasNull() ? null : st);
            LocalDateTime lida = data(rs.getTimestamp("lida_em"));
            ultima[0] = ultima[0] == null || (lida != null && lida.isAfter(ultima[0])) ? lida : ultima[0];
            totais[0]++;
            if (c.isAtiva()) {
                totais[1]++;
            }
            c.getAchados().addAll(achados(c, agora, dSemLogin, dSenha));
            if (!c.getAchados().isEmpty()) {
                c.getAchados().forEach(a -> r.getContagens().merge(a, 1, Integer::sum));
                comAchado.add(c);
            }
        });
        r.setContas(totais[0]);
        r.setAtivas(totais[1]);
        r.setUltimaVarredura(ultima[0]);
        // os mais graves primeiro: desativada no CO-TI, depois privilegiada sem uso
        comAchado.sort(Comparator.comparingInt((Conta c) -> c.getAchados().contains(DESATIVADO_NO_COTI) ? 0
                : c.getAchados().contains(PRIVILEGIADA) && c.getAchados().contains(SEM_USO) ? 1 : 2));
        r.setCortado(comAchado.size() > LIMITE_NA_TELA);
        r.getLista().addAll(comAchado.stream().limit(LIMITE_NA_TELA).toList());
        r.setTodas(comAchado);
        return r;
    }

    /** O que há de errado com a conta (vazio = nada). Só contas ativas no AD entram: as desativadas não oferecem risco. */
    static List<String> achados(Conta c, LocalDateTime agora, int diasSemLogin, int diasSenha) {
        List<String> l = new ArrayList<>();
        if (!c.isAtiva()) {
            return l;
        }
        if (Integer.valueOf(1).equals(c.getStatusNoCoti())) {
            l.add(DESATIVADO_NO_COTI);
        }
        boolean semUso = c.getUltimoLogin() != null ? c.getUltimoLogin().isBefore(agora.minusDays(diasSemLogin))
                : c.getCriadaEm() != null && c.getCriadaEm().isBefore(agora.minusDays(DIAS_NUNCA_USADA));
        if (semUso) {
            l.add(SEM_USO);
        }
        if (c.isPrivilegiada()) {
            l.add(PRIVILEGIADA);
        }
        if (c.isSenhaNuncaExpira()) {
            l.add(SENHA_NUNCA_EXPIRA);
        } else if (c.getSenhaTrocadaEm() != null && c.getSenhaTrocadaEm().isBefore(agora.minusDays(diasSenha))) {
            l.add(SENHA_ANTIGA);
        }
        return l;
    }

    // ======================================================================================= planilha

    public List<Planilha.Aba> exportar(int diasSemLogin, int diasSenha, Long userId) {
        Resultado r = resultado(diasSemLogin, diasSenha);
        List<List<Object>> linhas = new ArrayList<>();
        for (Conta c : r.getTodas()) {
            linhas.add(Arrays.asList(c.getLogin(), c.getNome(), c.getAchados().stream().map(ROTULOS::get).reduce((a, b) -> a + "; " + b).orElse(""),
                    c.getUltimoLogin(), c.getSenhaTrocadaEm(), c.getCriadaEm(), c.isBloqueada() ? "sim" : "não",
                    c.getGruposPrivilegiados(), c.getPessoa(), c.getStatusNoCoti() == null ? "sem vínculo"
                            : c.getStatusNoCoti() == 0 ? "ativa" : "desativada", c.getDescricao(), c.getDn()));
        }
        auditoria.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "higiene_ad", "linhas", linhas.size()));
        return List.of(new Planilha.Aba("Higiene do AD", List.of("Login", "Nome", "Achados", "Último login", "Senha trocada em",
                "Criada em", "Bloqueada", "Grupos de administradores", "Pessoa no CO-TI", "Situação no CO-TI", "Descrição", "DN"), linhas));
    }

    private static Timestamp ts(LocalDateTime t) {
        return t == null ? null : Timestamp.valueOf(t);
    }

    private static LocalDateTime data(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    private static String cortar(String s, int max) {
        return s == null ? null : s.length() > max ? s.substring(0, max) : s;
    }

}
