package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.SistemaDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.SistemaMapper;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Planilha dos sistemas que os formulários oferecem. */
@Service
public class PlanilhaSistemas extends ImportacaoCadastro<SistemaDO, CadastroVOs.SistemaSalvar> {

    private static final String NOME = "nome", ESCOPO = "escopo", SAUDE = "saude", ATIVO = "ativo";
    static final List<String> COLUNAS = List.of("Sistema", "Escopo", "Pede dados da Saúde", "Situação");

    @Resource
    private CadastroService cadastroService;
    @Resource
    private SistemaMapper sistemaMapper;

    public List<Planilha.Aba> planilha() {
        List<List<Object>> linhas = new ArrayList<>();
        for (SistemaDO s : cadastroService.listarSistemas(false)) {
            linhas.add(new ArrayList<>(List.of(s.getNome(), rotuloEscopo(s.getEscopo()),
                    Planilha.simNao(s.getExigeDadosSaude()), ativa(s.getAtivo()))));
        }
        return List.of(new Planilha.Aba("Sistemas", COLUNAS, linhas));
    }

    /** Como aparece na planilha e na tela */
    public static String rotuloEscopo(String escopo) {
        return switch (escopo == null ? "" : escopo) {
            case SistemaDO.SAUDE -> "Saúde";
            case SistemaDO.EDUCACAO -> "Educação";
            case SistemaDO.GERAL -> "Gerais";
            default -> escopo == null ? "" : escopo;
        };
    }

    /** "Saúde", "saude", "Educação", "Gerais", "Geral", "Outras secretarias"; o que não for nenhum segue para a validação recusar */
    static String lerEscopo(String v) {
        String t = Planilha.titulo(v);
        if (t.startsWith("saud")) {
            return SistemaDO.SAUDE;
        }
        if (t.startsWith("educ")) {
            return SistemaDO.EDUCACAO;
        }
        if (t.startsWith("ger") || t.startsWith("outr")) {
            return SistemaDO.GERAL;
        }
        return v;
    }

    @Override
    protected String recurso() {
        return "sistemas";
    }

    @Override
    protected Map<String, String> titulos() {
        return Map.of("sistema", NOME, "nome", NOME, "escopo", ESCOPO, "tipo", ESCOPO, "pededadosdasaude", SAUDE,
                "dadosdasaude", SAUDE, "situacao", ATIVO, "ativo", ATIVO);
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Sistema";
    }

    /** Mesma regra do cadastro: acento e maiúscula não fazem outro sistema */
    @Override
    protected String chave(String s) {
        return CadastroService.simples(s);
    }

    @Override
    protected List<SistemaDO> existentes() {
        return cadastroService.listarSistemas(false);
    }

    @Override
    protected Long id(SistemaDO e) {
        return e.getId();
    }

    @Override
    protected String nome(SistemaDO e) {
        return e.getNome();
    }

    @Override
    protected boolean retiravel(SistemaDO e) {
        return Boolean.TRUE.equals(e.getAtivo());
    }

    @Override
    protected CadastroVOs.SistemaSalvar montar(Map<String, String> c, SistemaDO atual, Set<String> novosAntes) {
        CadastroVOs.SistemaSalvar vo = new CadastroVOs.SistemaSalvar();
        vo.setId(atual == null ? null : atual.getId());
        vo.setNome(atual == null ? vazio(c.get(NOME)) : atual.getNome());
        String escopo = vazio(c.get(ESCOPO));
        vo.setEscopo(escopo == null ? (atual == null ? SistemaDO.GERAL : atual.getEscopo()) : lerEscopo(escopo));
        vo.setExigeDadosSaude(simNao(c, SAUDE, atual == null ? null : atual.getExigeDadosSaude(), false));
        vo.setAtivo(situacao(c, ATIVO, atual == null ? null : atual.getAtivo()));
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(SistemaDO atual, CadastroVOs.SistemaSalvar novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        comparar(m, "Escopo", n ? null : rotuloEscopo(atual.getEscopo()), rotuloEscopo(novo.getEscopo()));
        compararSimNao(m, "Pede dados da Saúde", n ? null : atual.getExigeDadosSaude(), novo.getExigeDadosSaude(), n);
        comparar(m, "Situação", n ? null : ativa(atual.getAtivo()), ativa(novo.getAtivo()));
        return m;
    }

    @Override
    protected void gravar(CadastroVOs.SistemaSalvar novo) {
        cadastroService.salvarSistema(novo);
    }

    @Override
    protected void retirar(SistemaDO e) {
        sistemaMapper.updateById(SistemaDO.builder().id(e.getId()).ativo(false).build());
    }

}
