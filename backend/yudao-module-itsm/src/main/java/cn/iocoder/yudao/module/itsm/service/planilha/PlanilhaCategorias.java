package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SlaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.CategoriaDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.CategoriaMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMapper;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import cn.iocoder.yudao.module.itsm.service.SlaService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Planilha das categorias. A categoria é identificada pelo caminho completo ("Rede > Wi-Fi > Sem sinal"): a superior
 * sai do próprio caminho, e uma subcategoria pode vir no arquivo junto com a superior nova. Técnico vai pelo login,
 * equipe e SLAs pelo nome.
 */
@Service
public class PlanilhaCategorias extends ImportacaoCadastro<CategoriaDO, PlanilhaCategorias.Nova> {

    private static final String NOME = "nome", CODIGO = "codigo", DESCRICAO = "descricao", TECNICO = "tecnico",
            EQUIPE = "equipe", SLA_ATENDIMENTO = "slaAtendimento", SLA_SOLUCAO = "slaSolucao", PORTAL = "portal",
            INCIDENTE = "incidente", REQUISICAO = "requisicao", ATIVO = "ativo", ORDEM = "ordem";
    static final List<String> COLUNAS = List.of("Categoria", "Código", "Descrição", "Técnico (login)", "Equipe",
            "SLA de atendimento", "SLA de solução", "No portal", "Incidente", "Requisição", "Situação", "Ordem");
    private static final String SEPARADOR = " > ";

    @Resource
    private CadastroService cadastroService;
    @Resource
    private SlaService slaService;
    @Resource
    private CategoriaMapper categoriaMapper;
    @Resource
    private EquipeMapper equipeMapper;
    @Resource
    private AdminUserApi adminUserApi;

    /** O que vai para o salvar, mais o caminho da superior quando ela também é nova neste arquivo */
    @Data
    public static class Nova {
        @Valid
        private CadastroVOs.CategoriaSalvar req;
        private String caminhoPai;
    }

    /** Nomes que a planilha mostra no lugar dos ids */
    private record Nomes(Map<Long, String> tecnicos, Map<Long, String> equipes, Map<Long, String> slas) {
    }

    public List<Planilha.Aba> planilha() {
        List<CategoriaDO> categorias = cadastroService.listarCategorias(false, false);
        Nomes nomes = nomes(categorias.stream().map(CategoriaDO::getTecnicoId).toList());
        List<List<Object>> linhas = new ArrayList<>();
        for (CategoriaDO c : categorias) {
            linhas.add(new ArrayList<>(Arrays.asList(c.getNomeCompleto(), c.getCodigo(), c.getDescricao(),
                    nomes.tecnicos().get(c.getTecnicoId()), nomes.equipes().get(c.getEquipeId()),
                    nomes.slas().get(c.getSlaAtendimentoId()), nomes.slas().get(c.getSlaSolucaoId()),
                    Planilha.simNao(c.getVisivelPortal()), Planilha.simNao(c.getParaIncidente()),
                    Planilha.simNao(c.getParaRequisicao()), ativa(c.getAtivo()), c.getOrdem())));
        }
        return List.of(new Planilha.Aba("Categorias", COLUNAS, linhas));
    }

    @Override
    protected String recurso() {
        return "categorias";
    }

    @Override
    protected Map<String, String> titulos() {
        Map<String, String> t = new HashMap<>();
        t.put("categoria", NOME);
        t.put("nomecompleto", NOME);
        t.put("codigo", CODIGO);
        t.put("descricao", DESCRICAO);
        t.put("tecnicologin", TECNICO);
        t.put("tecnico", TECNICO);
        t.put("equipe", EQUIPE);
        t.put("sladeatendimento", SLA_ATENDIMENTO);
        t.put("sladesolucao", SLA_SOLUCAO);
        t.put("noportal", PORTAL);
        t.put("incidente", INCIDENTE);
        t.put("requisicao", REQUISICAO);
        t.put("situacao", ATIVO);
        t.put("ativa", ATIVO);
        t.put("ordem", ORDEM);
        return t;
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Categoria";
    }

    @Override
    protected List<CategoriaDO> existentes() {
        return cadastroService.listarCategorias(false, false);
    }

    @Override
    protected Long id(CategoriaDO e) {
        return e.getId();
    }

    @Override
    protected String nome(CategoriaDO e) {
        return e.getNomeCompleto();
    }

    @Override
    protected boolean retiravel(CategoriaDO e) {
        return Boolean.TRUE.equals(e.getAtivo());
    }

    /** "Rede>Wi-Fi" e "rede >  wi-fi" são a mesma categoria */
    @Override
    protected String chave(String s) {
        return super.chave(s == null ? null : s.replaceAll("\\s*>\\s*", SEPARADOR));
    }

    /** Superiores antes das subcategorias */
    @Override
    protected List<Planilha.Linha> ordenar(List<Planilha.Linha> linhas) {
        return linhas.stream().sorted(Comparator.comparingInt(l -> partes(l.campos().get(NOME)).size())).toList();
    }

    @Override
    protected Nova montar(Map<String, String> c, CategoriaDO atual, Set<String> novosAntes) {
        CadastroVOs.CategoriaSalvar r = new CadastroVOs.CategoriaSalvar();
        Nova nova = new Nova();
        nova.setReq(r);
        boolean n = atual == null;
        if (n) {
            List<String> partes = partes(c.get(NOME));
            if (partes.stream().anyMatch(String::isEmpty)) {
                throw new IllegalArgumentException("o caminho da categoria tem um nível vazio");
            }
            r.setNome(partes.get(partes.size() - 1));
            r.setParentId(CategoriaDO.RAIZ);
            if (partes.size() > 1) {
                String caminhoPai = String.join(SEPARADOR, partes.subList(0, partes.size() - 1));
                CategoriaDO pai = existentes().stream().filter(x -> chave(x.getNomeCompleto()).equals(chave(caminhoPai)))
                        .findFirst().orElse(null);
                if (pai != null) {
                    r.setParentId(pai.getId());
                } else if (novosAntes.contains(chave(caminhoPai))) {
                    r.setParentId(null);
                    nova.setCaminhoPai(caminhoPai);
                } else {
                    throw new IllegalArgumentException("a categoria superior \"" + caminhoPai + "\" não existe nem está no arquivo");
                }
            }
        } else {
            r.setId(atual.getId());
            r.setNome(atual.getNome());
            r.setParentId(atual.getParentId());
        }
        r.setCodigo(texto(c, CODIGO, n ? null : atual.getCodigo()));
        r.setDescricao(texto(c, DESCRICAO, n ? null : atual.getDescricao()));
        r.setTecnicoId(c.containsKey(TECNICO) ? tecnico(c.get(TECNICO)) : n ? null : atual.getTecnicoId());
        r.setEquipeId(c.containsKey(EQUIPE) ? equipe(c.get(EQUIPE)) : n ? null : atual.getEquipeId());
        r.setSlaAtendimentoId(c.containsKey(SLA_ATENDIMENTO) ? sla(c.get(SLA_ATENDIMENTO), SlaService.TIPO_ATENDIMENTO)
                : n ? null : atual.getSlaAtendimentoId());
        r.setSlaSolucaoId(c.containsKey(SLA_SOLUCAO) ? sla(c.get(SLA_SOLUCAO), SlaService.TIPO_SOLUCAO)
                : n ? null : atual.getSlaSolucaoId());
        r.setVisivelPortal(simNao(c, PORTAL, n ? null : atual.getVisivelPortal(), true));
        r.setParaIncidente(simNao(c, INCIDENTE, n ? null : atual.getParaIncidente(), true));
        r.setParaRequisicao(simNao(c, REQUISICAO, n ? null : atual.getParaRequisicao(), true));
        r.setAtivo(situacao(c, ATIVO, n ? null : atual.getAtivo()));
        Integer ordem = inteiro(c, ORDEM, n ? null : atual.getOrdem(), "ordem");
        r.setOrdem(ordem == null ? 0 : ordem);
        return nova;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(CategoriaDO atual, Nova novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        CategoriaDO de = n ? new CategoriaDO() : atual;
        CadastroVOs.CategoriaSalvar r = novo.getReq();
        Nomes nomes = nomes(Arrays.asList(de.getTecnicoId(), r.getTecnicoId()));
        comparar(m, "Código", de.getCodigo(), r.getCodigo());
        comparar(m, "Descrição", de.getDescricao(), r.getDescricao());
        comparar(m, "Técnico", nomes.tecnicos().get(de.getTecnicoId()), nomes.tecnicos().get(r.getTecnicoId()));
        comparar(m, "Equipe", nomes.equipes().get(de.getEquipeId()), nomes.equipes().get(r.getEquipeId()));
        comparar(m, "SLA de atendimento", nomes.slas().get(de.getSlaAtendimentoId()), nomes.slas().get(r.getSlaAtendimentoId()));
        comparar(m, "SLA de solução", nomes.slas().get(de.getSlaSolucaoId()), nomes.slas().get(r.getSlaSolucaoId()));
        compararSimNao(m, "No portal", de.getVisivelPortal(), r.getVisivelPortal(), n);
        compararSimNao(m, "Incidente", de.getParaIncidente(), r.getParaIncidente(), n);
        compararSimNao(m, "Requisição", de.getParaRequisicao(), r.getParaRequisicao(), n);
        comparar(m, "Situação", n ? null : ativa(de.getAtivo()), ativa(r.getAtivo()));
        comparar(m, "Ordem", de.getOrdem(), r.getOrdem());
        return m;
    }

    @Override
    protected void gravar(Nova novo) {
        if (novo.getCaminhoPai() != null) {
            // a superior acabou de ser criada nesta mesma importação
            CategoriaDO pai = existentes().stream().filter(x -> chave(x.getNomeCompleto()).equals(chave(novo.getCaminhoPai())))
                    .findFirst().orElseThrow(() -> new IllegalStateException("categoria superior " + novo.getCaminhoPai()));
            novo.getReq().setParentId(pai.getId());
        }
        cadastroService.salvarCategoria(novo.getReq());
    }

    @Override
    protected void retirar(CategoriaDO e) {
        // a entidade inteira: os campos com updateStrategy ALWAYS seriam apagados num update parcial
        e.setAtivo(false);
        categoriaMapper.updateById(e);
    }

    @Override
    protected String aviso(CategoriaDO e) {
        return "Deixa de aparecer na abertura de chamados e no portal; os chamados antigos continuam com ela.";
    }

    // ----------------------------------------------------------------

    private static List<String> partes(String caminho) {
        return caminho == null ? List.of("") : Arrays.stream(caminho.split(">")).map(String::trim).toList();
    }

    private Long tecnico(String valor) {
        String login = vazio(valor);
        if (login == null) {
            return null;
        }
        AdminUserRespDTO u = adminUserApi.getUserByUsername(login);
        if (u == null) {
            throw new IllegalArgumentException("técnico com o login \"" + login + "\" não encontrado");
        }
        if (!Objects.equals(u.getStatus(), CommonStatusEnum.ENABLE.getStatus())) {
            throw new IllegalArgumentException("o técnico \"" + login + "\" está desativado");
        }
        return u.getId();
    }

    private Long equipe(String valor) {
        String nome = vazio(valor);
        if (nome == null) {
            return null;
        }
        List<EquipeDO> achadas = equipeMapper.selectList().stream().filter(e -> chave(e.getNome()).equals(chave(nome))).toList();
        if (achadas.isEmpty()) {
            throw new IllegalArgumentException("equipe \"" + nome + "\" não encontrada");
        }
        return achadas.get(0).getId();
    }

    private Long sla(String valor, int tipo) {
        String nome = vazio(valor);
        if (nome == null) {
            return null;
        }
        List<SlaVOs.Sla> achados = slaService.listarSlas().stream().filter(s -> chave(s.getNome()).equals(chave(nome))).toList();
        if (achados.isEmpty()) {
            throw new IllegalArgumentException("SLA \"" + nome + "\" não encontrado");
        }
        return achados.stream().filter(s -> Objects.equals(s.getTipo(), tipo)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("o SLA \"" + nome + "\" é de "
                        + (tipo == SlaService.TIPO_ATENDIMENTO ? "solução, não de atendimento" : "atendimento, não de solução")))
                .getId();
    }

    private Nomes nomes(List<Long> tecnicos) {
        Map<Long, String> t = new HashMap<>();
        adminUserApi.getUserMap(tecnicos.stream().filter(Objects::nonNull).toList()).forEach((id, u) -> t.put(id, u.getUsername()));
        Map<Long, String> e = new HashMap<>();
        equipeMapper.selectList().forEach(x -> e.put(x.getId(), x.getNome()));
        Map<Long, String> s = new HashMap<>();
        slaService.listarSlas().forEach(x -> s.put(x.getId(), x.getNome()));
        return new Nomes(t, e, s);
    }

}
