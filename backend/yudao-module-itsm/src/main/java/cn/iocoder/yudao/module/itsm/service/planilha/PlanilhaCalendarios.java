package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SlaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.FeriadoDO;
import cn.iocoder.yudao.module.itsm.service.SlaService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Planilha dos calendários de expediente: uma coluna por dia da semana, com os horários como "08:00-12:00, 13:00-17:00"
 * (em branco = sem expediente), e os feriados como "Carnaval (17/02/2026); Natal (25/12/2026)". Os feriados precisam
 * existir antes: importe a planilha de feriados primeiro.
 */
@Service
public class PlanilhaCalendarios extends ImportacaoCadastro<SlaVOs.Calendario, SlaVOs.Calendario> {

    private static final String NOME = "nome", DESCRICAO = "descricao", FERIADOS = "feriados";
    private static final List<String> DIAS = List.of("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo");
    static final List<String> COLUNAS;

    static {
        List<String> c = new ArrayList<>(List.of("Calendário", "Descrição"));
        c.addAll(DIAS);
        c.add("Feriados");
        COLUNAS = List.copyOf(c);
    }

    /** 8:00-12:00, 08:00 – 12:00, 08:00 às 12:00, 08:00 a 12:00 */
    private static final Pattern PERIODO = Pattern.compile("^(\\d{1,2}):(\\d{2})\\s*(?:-|–|às|as|a|até|ate)\\s*(\\d{1,2}):(\\d{2})$");

    @Resource
    private SlaService slaService;

    public List<Planilha.Aba> planilha() {
        Map<Long, String> feriados = feriados();
        List<List<Object>> linhas = new ArrayList<>();
        for (SlaVOs.Calendario c : slaService.listarCalendarios()) {
            List<Object> l = new ArrayList<>(Arrays.asList(c.getNome(), c.getDescricao()));
            for (int dia = 1; dia <= 7; dia++) {
                l.add(horario(c.getPeriodos(), dia));
            }
            l.add(feriados(c.getFeriadoIds(), feriados));
            linhas.add(l);
        }
        return List.of(new Planilha.Aba("Calendários", COLUNAS, linhas));
    }

    @Override
    protected String recurso() {
        return "calendarios";
    }

    @Override
    protected Map<String, String> titulos() {
        Map<String, String> t = new HashMap<>();
        t.put("calendario", NOME);
        t.put("nome", NOME);
        t.put("descricao", DESCRICAO);
        t.put("feriados", FERIADOS);
        for (int dia = 1; dia <= 7; dia++) {
            t.put(Planilha.titulo(DIAS.get(dia - 1)), dia(dia));
        }
        return t;
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Calendário";
    }

    @Override
    protected List<SlaVOs.Calendario> existentes() {
        return slaService.listarCalendarios();
    }

    @Override
    protected Long id(SlaVOs.Calendario e) {
        return e.getId();
    }

    @Override
    protected String nome(SlaVOs.Calendario e) {
        return e.getNome();
    }

    /** O calendário de um SLA não pode sair: o SLA ficaria sem expediente */
    @Override
    protected boolean retiravel(SlaVOs.Calendario e) {
        return slaService.listarSlas().stream().noneMatch(s -> e.getId().equals(s.getCalendarioId()));
    }

    @Override
    protected SlaVOs.Calendario montar(Map<String, String> c, SlaVOs.Calendario atual, Set<String> novosAntes) {
        SlaVOs.Calendario vo = new SlaVOs.Calendario();
        boolean n = atual == null;
        vo.setId(n ? null : atual.getId());
        vo.setNome(n ? vazio(c.get(NOME)) : atual.getNome());
        vo.setDescricao(texto(c, DESCRICAO, n ? null : atual.getDescricao()));
        List<SlaVOs.Periodo> periodos = new ArrayList<>();
        for (int dia = 1; dia <= 7; dia++) {
            if (c.containsKey(dia(dia))) {
                periodos.addAll(periodos(c.get(dia(dia)), dia));
            } else if (!n) {
                int d = dia;
                atual.getPeriodos().stream().filter(p -> p.getDiaSemana() == d).forEach(periodos::add);
            }
        }
        vo.setPeriodos(periodos);
        vo.setFeriadoIds(c.containsKey(FERIADOS) ? feriadoIds(c.get(FERIADOS))
                : n ? new ArrayList<>() : new ArrayList<>(atual.getFeriadoIds()));
        return vo;
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(SlaVOs.Calendario atual, SlaVOs.Calendario novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        SlaVOs.Calendario de = n ? new SlaVOs.Calendario() : atual;
        Map<Long, String> feriados = feriados();
        comparar(m, "Descrição", de.getDescricao(), novo.getDescricao());
        for (int dia = 1; dia <= 7; dia++) {
            comparar(m, DIAS.get(dia - 1), horario(de.getPeriodos(), dia), horario(novo.getPeriodos(), dia));
        }
        comparar(m, "Feriados", feriados(de.getFeriadoIds(), feriados), feriados(novo.getFeriadoIds(), feriados));
        return m;
    }

    @Override
    protected void gravar(SlaVOs.Calendario novo) {
        slaService.salvarCalendario(novo);
    }

    @Override
    protected void retirar(SlaVOs.Calendario e) {
        slaService.excluirCalendario(e.getId());
    }

    // ----------------------------------------------------------------

    private static String dia(int dia) {
        return "dia" + dia;
    }

    private static String horario(List<SlaVOs.Periodo> periodos, int dia) {
        return periodos.stream().filter(p -> p.getDiaSemana() == dia).sorted(Comparator.comparing(SlaVOs.Periodo::getInicio))
                .map(p -> p.getInicio() + "-" + p.getFim()).collect(Collectors.joining(", "));
    }

    /** "08:00-12:00, 13:00-17:00" → períodos do dia; o fim pode ser 24:00 (até a meia-noite) */
    private static List<SlaVOs.Periodo> periodos(String valor, int dia) {
        List<SlaVOs.Periodo> out = new ArrayList<>();
        String v = vazio(valor);
        if (v == null) {
            return out;
        }
        List<int[]> faixas = new ArrayList<>();
        for (String parte : v.split("[,;\\n]")) {
            String p = parte.trim().toLowerCase(java.util.Locale.ROOT);
            if (p.isEmpty()) {
                continue;
            }
            Matcher x = PERIODO.matcher(p);
            if (!x.matches()) {
                throw new IllegalArgumentException(DIAS.get(dia - 1) + ": use horários como 08:00-12:00 em vez de \"" + parte.trim() + "\"");
            }
            int ini = minutos(x.group(1), x.group(2)), fim = minutos(x.group(3), x.group(4));
            if (ini < 0 || fim < 0 || ini >= 24 * 60 || fim > 24 * 60 || fim <= ini) {
                throw new IllegalArgumentException(DIAS.get(dia - 1) + ": o horário \"" + parte.trim() + "\" não é válido");
            }
            for (int[] o : faixas) {
                if (ini < o[1] && o[0] < fim) {
                    throw new IllegalArgumentException(DIAS.get(dia - 1) + ": os horários se sobrepõem");
                }
            }
            faixas.add(new int[]{ini, fim});
            SlaVOs.Periodo per = new SlaVOs.Periodo();
            per.setDiaSemana(dia);
            per.setInicio(hora(ini));
            per.setFim(hora(fim));
            out.add(per);
        }
        return out;
    }

    private static int minutos(String h, String m) {
        int hh = Integer.parseInt(h), mm = Integer.parseInt(m);
        return mm > 59 ? -1 : hh * 60 + mm;
    }

    private static String hora(int minutos) {
        return String.format("%02d:%02d", minutos / 60, minutos % 60);
    }

    /** id → "Carnaval (17/02/2026)" */
    private Map<Long, String> feriados() {
        Map<Long, String> m = new HashMap<>();
        for (FeriadoDO f : slaService.listarFeriados()) {
            m.put(f.getId(), PlanilhaFeriados.identificar(f.getNome(), f.getDataInicio()));
        }
        return m;
    }

    private static String feriados(List<Long> ids, Map<Long, String> nomes) {
        TreeSet<String> s = new TreeSet<>();
        ids.forEach(id -> s.add(nomes.getOrDefault(id, "#" + id)));
        return String.join("; ", s);
    }

    /** Aceita "Carnaval (17/02/2026)" ou só "Natal" quando há um feriado só com esse nome */
    private List<Long> feriadoIds(String valor) {
        Set<Long> ids = new LinkedHashSet<>();
        String v = vazio(valor);
        if (v == null) {
            return new ArrayList<>();
        }
        List<FeriadoDO> todos = slaService.listarFeriados();
        for (String parte : v.split("[;\\n]")) {
            String p = vazio(parte);
            if (p == null) {
                continue;
            }
            List<FeriadoDO> achados = todos.stream().filter(f -> chave(PlanilhaFeriados.identificar(f.getNome(), f.getDataInicio()))
                    .equals(chave(p))).toList();
            if (achados.isEmpty()) {
                achados = todos.stream().filter(f -> chave(f.getNome()).equals(chave(p))).toList();
                if (achados.size() > 1) {
                    throw new IllegalArgumentException("há " + achados.size() + " feriados \"" + p + "\": informe a data, como "
                            + PlanilhaFeriados.identificar(achados.get(0).getNome(), achados.get(0).getDataInicio()));
                }
            }
            if (achados.isEmpty()) {
                throw new IllegalArgumentException("feriado \"" + p + "\" não encontrado: importe primeiro a planilha de feriados");
            }
            ids.add(achados.get(0).getId());
        }
        return new ArrayList<>(ids);
    }

}
