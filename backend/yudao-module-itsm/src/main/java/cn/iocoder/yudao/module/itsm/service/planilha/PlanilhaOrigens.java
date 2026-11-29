package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.OrigemDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.OrigemMapper;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Planilha das origens (canais de entrada dos chamados). */
@Service
public class PlanilhaOrigens extends ImportacaoCadastro<OrigemDO, CadastroVOs.OrigemSalvar> {

    private static final String NOME = "nome", PORTAL = "portal", EMAIL = "email", ATIVO = "ativo";
    static final List<String> COLUNAS = List.of("Origem", "Padrão do portal", "Padrão do e-mail", "Situação");

    @Resource
    private CadastroService cadastroService;
    @Resource
    private OrigemMapper origemMapper;

    public List<Planilha.Aba> planilha() {
        List<List<Object>> linhas = new ArrayList<>();
        for (OrigemDO o : cadastroService.listarOrigens(false)) {
            linhas.add(new ArrayList<>(List.of(o.getNome(), Planilha.simNao(o.getPadraoPortal()),
                    Planilha.simNao(o.getPadraoEmail()), ativa(o.getAtivo()))));
        }
        return List.of(new Planilha.Aba("Origens", COLUNAS, linhas));
    }

    @Override
    protected String recurso() {
        return "origens";
    }

    @Override
    protected Map<String, String> titulos() {
        return Map.of("origem", NOME, "nome", NOME, "padraodoportal", PORTAL, "padraodoemail", EMAIL,
                "situacao", ATIVO, "ativa", ATIVO);
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Origem";
    }

    @Override
    protected List<OrigemDO> existentes() {
        return cadastroService.listarOrigens(false);
    }

    @Override
    protected Long id(OrigemDO e) {
        return e.getId();
    }

    @Override
    protected String nome(OrigemDO e) {
        return e.getNome();
    }

    @Override
    protected boolean retiravel(OrigemDO e) {
        return Boolean.TRUE.equals(e.getAtivo());
    }

    @Override
    protected CadastroVOs.OrigemSalvar montar(Map<String, String> c, OrigemDO atual, Set<String> novosAntes) {
        CadastroVOs.OrigemSalvar vo = new CadastroVOs.OrigemSalvar();
        vo.setId(atual == null ? null : atual.getId());
        vo.setNome(atual == null ? vazio(c.get(NOME)) : atual.getNome());
        vo.setPadraoPortal(simNao(c, PORTAL, atual == null ? null : atual.getPadraoPortal(), false));
        vo.setPadraoEmail(simNao(c, EMAIL, atual == null ? null : atual.getPadraoEmail(), false));
        vo.setAtivo(situacao(c, ATIVO, atual == null ? null : atual.getAtivo()));
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(OrigemDO atual, CadastroVOs.OrigemSalvar novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        OrigemDO de = n ? new OrigemDO() : atual;
        compararSimNao(m, "Padrão do portal", de.getPadraoPortal(), novo.getPadraoPortal(), n);
        compararSimNao(m, "Padrão do e-mail", de.getPadraoEmail(), novo.getPadraoEmail(), n);
        comparar(m, "Situação", n ? null : ativa(de.getAtivo()), ativa(novo.getAtivo()));
        return m;
    }

    @Override
    protected void gravar(CadastroVOs.OrigemSalvar novo) {
        cadastroService.salvarOrigem(novo);
    }

    @Override
    protected void retirar(OrigemDO e) {
        origemMapper.updateById(OrigemDO.builder().id(e.getId()).ativo(false).build());
    }

}
