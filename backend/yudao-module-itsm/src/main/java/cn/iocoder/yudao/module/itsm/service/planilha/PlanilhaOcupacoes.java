package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.OcupacaoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.OcupacaoMapper;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Planilha das ocupações (CBO) que os formulários oferecem. */
@Service
public class PlanilhaOcupacoes extends ImportacaoCadastro<OcupacaoDO, CadastroVOs.OcupacaoSalvar> {

    private static final String NOME = "nome", CODIGO = "codigo", MICROAREA = "microarea", ATIVO = "ativo";
    static final List<String> COLUNAS = List.of("Ocupação", "Código CBO", "Pede microárea", "Situação");

    @Resource
    private CadastroService cadastroService;
    @Resource
    private OcupacaoMapper ocupacaoMapper;

    public List<Planilha.Aba> planilha() {
        List<List<Object>> linhas = new ArrayList<>();
        for (OcupacaoDO o : cadastroService.listarOcupacoes(false)) {
            linhas.add(new ArrayList<>(List.of(o.getNome(), o.getCodigo() == null ? "" : o.getCodigo(),
                    Planilha.simNao(o.getExigeMicroarea()), ativa(o.getAtivo()))));
        }
        return List.of(new Planilha.Aba("Ocupações", COLUNAS, linhas));
    }

    @Override
    protected String recurso() {
        return "ocupacoes";
    }

    @Override
    protected Map<String, String> titulos() {
        return Map.of("ocupacao", NOME, "nome", NOME, "codigocbo", CODIGO, "codigo", CODIGO, "cbo", CODIGO,
                "pedemicroarea", MICROAREA, "microarea", MICROAREA, "situacao", ATIVO, "ativa", ATIVO);
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Ocupação";
    }

    /** Mesma regra do cadastro: acento e maiúscula não fazem outra ocupação */
    @Override
    protected String chave(String s) {
        return CadastroService.simples(s);
    }

    @Override
    protected List<OcupacaoDO> existentes() {
        return cadastroService.listarOcupacoes(false);
    }

    @Override
    protected Long id(OcupacaoDO e) {
        return e.getId();
    }

    @Override
    protected String nome(OcupacaoDO e) {
        return e.getNome();
    }

    @Override
    protected boolean retiravel(OcupacaoDO e) {
        return Boolean.TRUE.equals(e.getAtivo());
    }

    @Override
    protected CadastroVOs.OcupacaoSalvar montar(Map<String, String> c, OcupacaoDO atual, Set<String> novosAntes) {
        CadastroVOs.OcupacaoSalvar vo = new CadastroVOs.OcupacaoSalvar();
        vo.setId(atual == null ? null : atual.getId());
        vo.setNome(atual == null ? vazio(c.get(NOME)) : atual.getNome());
        vo.setCodigo(texto(c, CODIGO, atual == null ? null : atual.getCodigo()));
        vo.setExigeMicroarea(simNao(c, MICROAREA, atual == null ? null : atual.getExigeMicroarea(), false));
        vo.setAtivo(situacao(c, ATIVO, atual == null ? null : atual.getAtivo()));
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(OcupacaoDO atual, CadastroVOs.OcupacaoSalvar novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        comparar(m, "Código CBO", n ? null : atual.getCodigo(), novo.getCodigo());
        compararSimNao(m, "Pede microárea", n ? null : atual.getExigeMicroarea(), novo.getExigeMicroarea(), n);
        comparar(m, "Situação", n ? null : ativa(atual.getAtivo()), ativa(novo.getAtivo()));
        return m;
    }

    @Override
    protected void gravar(CadastroVOs.OcupacaoSalvar novo) {
        cadastroService.salvarOcupacao(novo);
    }

    @Override
    protected void retirar(OcupacaoDO e) {
        ocupacaoMapper.updateById(OcupacaoDO.builder().id(e.getId()).ativo(false).build());
    }

}
