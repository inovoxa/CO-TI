package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMapper;
import cn.iocoder.yudao.module.itsm.dominio.Distribuicao;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Planilha das equipes técnicas. Os membros vão pelo login (o mesmo do AD), que é o que vale de uma instalação para
 * outra: o id do usuário muda, o login não.
 */
@Service
public class PlanilhaEquipes extends ImportacaoCadastro<CadastroVOs.EquipeResp, CadastroVOs.EquipeSalvar> {

    private static final String NOME = "nome", DESCRICAO = "descricao", EMAIL = "email", GRUPO_AD = "grupoAd",
            MEMBROS = "membros", SUPERVISORES = "supervisores", DISTRIBUICAO = "distribuicao", ATIVO = "ativo";
    static final List<String> COLUNAS = List.of("Equipe", "Descrição", "E-mail", "Grupo do AD", "Membros (login)",
            "Supervisores (login)", "Distribuição", "Situação");

    @Resource
    private CadastroService cadastroService;
    @Resource
    private EquipeMapper equipeMapper;
    @Resource
    private AdminUserApi adminUserApi;

    public List<Planilha.Aba> planilha() {
        List<CadastroVOs.EquipeResp> equipes = cadastroService.listarEquipes(false);
        Map<Long, String> logins = logins(equipes);
        List<List<Object>> linhas = new ArrayList<>();
        for (CadastroVOs.EquipeResp e : equipes) {
            linhas.add(new ArrayList<>(Arrays.asList(e.getNome(), e.getDescricao(), e.getEmail(), e.getGrupoAd(),
                    lista(e.getMembros(), m -> true, logins), lista(e.getMembros(), m -> Boolean.TRUE.equals(m.getSupervisor()), logins),
                    distribuicao(e.getDistribuicao()), ativa(e.getAtivo()))));
        }
        return List.of(new Planilha.Aba("Equipes", COLUNAS, linhas));
    }

    @Override
    protected String recurso() {
        return "equipes";
    }

    @Override
    protected Map<String, String> titulos() {
        Map<String, String> t = new HashMap<>();
        t.put("equipe", NOME);
        t.put("nome", NOME);
        t.put("descricao", DESCRICAO);
        t.put("email", EMAIL);
        t.put("grupodoad", GRUPO_AD);
        t.put("membroslogin", MEMBROS);
        t.put("membros", MEMBROS);
        t.put("supervisoreslogin", SUPERVISORES);
        t.put("supervisores", SUPERVISORES);
        t.put("distribuicao", DISTRIBUICAO);
        t.put("situacao", ATIVO);
        t.put("ativa", ATIVO);
        return t;
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Equipe";
    }

    @Override
    protected List<CadastroVOs.EquipeResp> existentes() {
        return cadastroService.listarEquipes(false);
    }

    @Override
    protected Long id(CadastroVOs.EquipeResp e) {
        return e.getId();
    }

    @Override
    protected String nome(CadastroVOs.EquipeResp e) {
        return e.getNome();
    }

    @Override
    protected boolean retiravel(CadastroVOs.EquipeResp e) {
        return Boolean.TRUE.equals(e.getAtivo());
    }

    @Override
    protected CadastroVOs.EquipeSalvar montar(Map<String, String> c, CadastroVOs.EquipeResp atual, Set<String> novosAntes) {
        CadastroVOs.EquipeSalvar vo = new CadastroVOs.EquipeSalvar();
        boolean n = atual == null;
        vo.setId(n ? null : atual.getId());
        vo.setNome(n ? vazio(c.get(NOME)) : atual.getNome());
        vo.setDescricao(texto(c, DESCRICAO, n ? null : atual.getDescricao()));
        vo.setEmail(texto(c, EMAIL, n ? null : atual.getEmail()));
        vo.setGrupoAd(texto(c, GRUPO_AD, n ? null : atual.getGrupoAd()));
        vo.setAtivo(situacao(c, ATIVO, n ? null : atual.getAtivo()));
        vo.setDistribuicao(lerDistribuicao(c.get(DISTRIBUICAO), n ? null : atual.getDistribuicao()));

        // membros pelo login, mantendo a ordem em que vieram; supervisor que não está em Membros entra também
        Map<Long, CadastroVOs.Membro> membros = new LinkedHashMap<>();
        if (c.containsKey(MEMBROS)) {
            usuarios(c.get(MEMBROS)).forEach(id -> membros.put(id, membro(id, false)));
        } else if (!n) {
            atual.getMembros().forEach(m -> membros.put(m.getUserId(), membro(m.getUserId(), m.getSupervisor())));
        }
        if (c.containsKey(SUPERVISORES)) {
            membros.values().forEach(m -> m.setSupervisor(false));
            usuarios(c.get(SUPERVISORES)).forEach(id -> membros.computeIfAbsent(id, x -> membro(x, true)).setSupervisor(true));
        }
        vo.setMembros(new ArrayList<>(membros.values()));
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(CadastroVOs.EquipeResp atual, CadastroVOs.EquipeSalvar novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        CadastroVOs.EquipeResp de = n ? new CadastroVOs.EquipeResp() : atual;
        List<CadastroVOs.Membro> membrosDe = n ? List.of() : de.getMembros();
        Map<Long, String> logins = logins(n ? List.of() : List.of(de), novo.getMembros());
        comparar(m, "Descrição", de.getDescricao(), novo.getDescricao());
        comparar(m, "E-mail", de.getEmail(), novo.getEmail());
        comparar(m, "Grupo do AD", de.getGrupoAd(), novo.getGrupoAd());
        comparar(m, "Membros", lista(membrosDe, x -> true, logins), lista(novo.getMembros(), x -> true, logins));
        comparar(m, "Supervisores", lista(membrosDe, x -> Boolean.TRUE.equals(x.getSupervisor()), logins),
                lista(novo.getMembros(), x -> Boolean.TRUE.equals(x.getSupervisor()), logins));
        comparar(m, "Distribuição", n ? null : distribuicao(de.getDistribuicao()), distribuicao(novo.getDistribuicao()));
        comparar(m, "Situação", n ? null : ativa(de.getAtivo()), ativa(novo.getAtivo()));
        return m;
    }

    @Override
    protected void gravar(CadastroVOs.EquipeSalvar novo) {
        cadastroService.salvarEquipe(novo);
    }

    @Override
    protected void retirar(CadastroVOs.EquipeResp e) {
        equipeMapper.updateById(EquipeDO.builder().id(e.getId()).ativo(false).build());
    }

    @Override
    protected String aviso(CadastroVOs.EquipeResp e) {
        return "Deixa de aparecer para atribuir chamados; os membros continuam cadastrados.";
    }

    // ----------------------------------------------------------------

    private static String distribuicao(String modo) {
        String r = Distribuicao.rotulo(modo);
        return Character.toUpperCase(r.charAt(0)) + r.substring(1);
    }

    /** Nenhuma, Rodízio ou Menos ocupado; em branco mantém (ou nenhuma, na equipe nova) */
    private static String lerDistribuicao(String valor, String atual) {
        String v = vazio(valor);
        if (v == null) {
            return atual == null ? Distribuicao.NENHUMA : atual;
        }
        return switch (Planilha.titulo(v)) {
            case "nenhuma", "nao", "" -> Distribuicao.NENHUMA;
            case "rodizio" -> Distribuicao.RODIZIO;
            case "menosocupado" -> Distribuicao.MENOS_OCUPADO;
            default -> throw new IllegalArgumentException("distribuição: use Nenhuma, Rodízio ou Menos ocupado em vez de \"" + v + "\"");
        };
    }

    /** "joao.silva, maria; pedro" → ids; login que não existe ou está desativado recusa a linha */
    private List<Long> usuarios(String valor) {
        List<Long> ids = new ArrayList<>();
        for (String login : (valor == null ? "" : valor).split("[,;\\n]")) {
            String l = login.trim();
            if (l.isEmpty()) {
                continue;
            }
            AdminUserRespDTO u = adminUserApi.getUserByUsername(l);
            if (u == null) {
                throw new IllegalArgumentException("usuário com o login \"" + l + "\" não encontrado");
            }
            if (!Objects.equals(u.getStatus(), CommonStatusEnum.ENABLE.getStatus())) {
                throw new IllegalArgumentException("o usuário \"" + l + "\" está desativado");
            }
            if (!ids.contains(u.getId())) {
                ids.add(u.getId());
            }
        }
        return ids;
    }

    private static CadastroVOs.Membro membro(Long userId, Boolean supervisor) {
        CadastroVOs.Membro m = new CadastroVOs.Membro();
        m.setUserId(userId);
        m.setSupervisor(Boolean.TRUE.equals(supervisor));
        return m;
    }

    @SafeVarargs
    private Map<Long, String> logins(Collection<CadastroVOs.EquipeResp> equipes, Collection<CadastroVOs.Membro>... outros) {
        Set<Long> ids = equipes.stream().flatMap(e -> e.getMembros().stream()).map(CadastroVOs.Membro::getUserId)
                .collect(Collectors.toSet());
        for (Collection<CadastroVOs.Membro> o : outros) {
            o.forEach(m -> ids.add(m.getUserId()));
        }
        Map<Long, String> out = new HashMap<>();
        adminUserApi.getUserMap(ids).forEach((id, u) -> out.put(id, u.getUsername()));
        return out;
    }

    /** Logins em ordem alfabética, para a comparação não acusar mudança só pela ordem */
    private static String lista(Collection<CadastroVOs.Membro> membros, Predicate<CadastroVOs.Membro> filtro, Map<Long, String> logins) {
        TreeSet<String> nomes = new TreeSet<>();
        membros.stream().filter(filtro).forEach(m -> nomes.add(logins.getOrDefault(m.getUserId(), "#" + m.getUserId())));
        return String.join(", ", nomes);
    }

}
