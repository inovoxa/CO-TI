package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SlaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.FeriadoDO;
import cn.iocoder.yudao.module.itsm.service.SlaService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Planilha dos feriados. O feriado é identificado pelo nome junto com a data: "Carnaval" de 2026 e de 2027 são dois
 * cadastros. Por isso, mudar a data pela planilha cria outro feriado; o que muda num já cadastrado é o último dia e se
 * ele repete todo ano.
 */
@Service
public class PlanilhaFeriados extends ImportacaoCadastro<FeriadoDO, SlaVOs.Feriado> {

    private static final String NOME = "nome", INICIO = "inicio", FIM = "fim", PERPETUO = "perpetuo";
    static final List<String> COLUNAS = List.of("Feriado", "Data", "Até", "Repete todo ano");

    @Resource
    private SlaService slaService;

    public List<Planilha.Aba> planilha() {
        List<List<Object>> linhas = new ArrayList<>();
        for (FeriadoDO f : slaService.listarFeriados()) {
            linhas.add(new ArrayList<>(Arrays.asList(f.getNome(), data(f.getDataInicio()),
                    Objects.equals(f.getDataFim(), f.getDataInicio()) ? null : data(f.getDataFim()), Planilha.simNao(f.getPerpetuo()))));
        }
        return List.of(new Planilha.Aba("Feriados", COLUNAS, linhas));
    }

    /** "Carnaval (17/02/2026)", como os calendários também citam o feriado na planilha deles */
    static String identificar(String nome, LocalDate inicio) {
        return nome.trim() + " (" + data(inicio) + ")";
    }

    @Override
    protected String recurso() {
        return "feriados";
    }

    @Override
    protected Map<String, String> titulos() {
        return Map.of("feriado", NOME, "nome", NOME, "data", INICIO, "datainicial", INICIO, "inicio", INICIO,
                "ate", FIM, "datafinal", FIM, "fim", FIM, "repetetodoano", PERPETUO);
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Feriado";
    }

    @Override
    protected String identificacao(Map<String, String> c) {
        String nome = vazio(c.get(NOME));
        if (nome == null) {
            return null;
        }
        LocalDate inicio = data(c.get(INICIO), "a data");
        if (inicio == null) {
            throw new IllegalArgumentException("informe a data do feriado \"" + nome + "\"");
        }
        return identificar(nome, inicio);
    }

    @Override
    protected List<FeriadoDO> existentes() {
        return slaService.listarFeriados();
    }

    @Override
    protected Long id(FeriadoDO e) {
        return e.getId();
    }

    @Override
    protected String nome(FeriadoDO e) {
        return identificar(e.getNome(), e.getDataInicio());
    }

    @Override
    protected boolean retiravel(FeriadoDO e) {
        return true;
    }

    @Override
    protected SlaVOs.Feriado montar(Map<String, String> c, FeriadoDO atual, Set<String> novosAntes) {
        SlaVOs.Feriado vo = new SlaVOs.Feriado();
        boolean n = atual == null;
        vo.setId(n ? null : atual.getId());
        vo.setNome(n ? vazio(c.get(NOME)) : atual.getNome());
        vo.setDataInicio(n ? data(c.get(INICIO), "a data") : atual.getDataInicio());
        // "Até" em branco é feriado de um dia só
        LocalDate fim = c.containsKey(FIM) ? data(c.get(FIM), "o último dia") : n ? null : atual.getDataFim();
        vo.setDataFim(fim == null ? vo.getDataInicio() : fim);
        vo.setPerpetuo(simNao(c, PERPETUO, n ? null : atual.getPerpetuo(), false));
        if (vo.getDataFim().isBefore(vo.getDataInicio()) && !vo.getPerpetuo()) {
            throw new IllegalArgumentException("o último dia é anterior à data do feriado");
        }
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(FeriadoDO atual, SlaVOs.Feriado novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        FeriadoDO de = n ? new FeriadoDO() : atual;
        comparar(m, "Até", data(de.getDataFim()), data(novo.getDataFim()));
        compararSimNao(m, "Repete todo ano", de.getPerpetuo(), novo.getPerpetuo(), n);
        return m;
    }

    @Override
    protected void gravar(SlaVOs.Feriado novo) {
        slaService.salvarFeriado(novo);
    }

    @Override
    protected void retirar(FeriadoDO e) {
        slaService.excluirFeriado(e.getId());
    }

    @Override
    protected String aviso(FeriadoDO e) {
        return "Sai dos calendários que o usam: os prazos de SLA passam a contar esse dia como útil.";
    }

}
