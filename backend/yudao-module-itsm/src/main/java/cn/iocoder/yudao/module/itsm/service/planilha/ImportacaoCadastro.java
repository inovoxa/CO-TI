package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.PLANILHA_INVALIDA;

/**
 * Importa a planilha que o Exportar de um cadastro gera. O registro é achado pelo nome (a coluna obrigatória); coluna
 * que não veio no arquivo mantém o que está cadastrado.
 *
 * <p>Primeiro {@link #analisar} mostra o que será adicionado, atualizado e o que não está no arquivo, sem gravar.
 * {@link #aplicar} refaz a análise sobre o cadastro de agora e grava tudo numa transação só. Quem não está no arquivo só
 * sai quando o usuário marcar, para um arquivo exportado pela metade não sumir com o resto. O que os chamados usam
 * (categoria, equipe, origem, SLA) é desativado, nunca apagado; feriado e calendário, que não têm situação, são removidos.
 *
 * @param <E> o registro cadastrado
 * @param <V> o que vai para o salvar do serviço
 */
public abstract class ImportacaoCadastro<E, V> {

    static final int MAX_LINHAS = 5000;
    private static final int MAX_ERROS = 100;

    @Resource
    private AuditoriaService auditoriaService;
    @Resource
    private Validator validator;

    /** Nome usado na auditoria, como "categorias" */
    protected abstract String recurso();

    /** Título da coluna (já passado por {@link Planilha#titulo}) → campo */
    protected abstract Map<String, String> titulos();

    /** Campo que identifica o registro e o título que a tela mostra para ele */
    protected abstract String campoNome();

    protected abstract String colunaNome();

    protected abstract List<E> existentes();

    protected abstract Long id(E e);

    protected abstract String nome(E e);

    /** Pode ser oferecido para sair quando não está no arquivo (o já inativo, por exemplo, não é) */
    protected abstract boolean retiravel(E e);

    /**
     * Monta o que será salvo a partir da linha. {@code atual} vem nulo para registro novo; {@code novosAntes} tem a chave
     * dos novos que vieram antes no arquivo (uma subcategoria pode apontar para uma categoria que ainda vai ser criada).
     *
     * @throws IllegalArgumentException linha com problema, com a mensagem para o usuário
     */
    protected abstract V montar(Map<String, String> c, E atual, Set<String> novosAntes);

    protected abstract List<PlanilhaVOs.Mudanca> mudancas(E atual, V novo);

    /** Chamado dentro da transação, na ordem do arquivo */
    protected abstract void gravar(V novo);

    /** Tira o ausente que o usuário marcou: desativa o que tem situação, remove o que não tem */
    protected abstract void retirar(E e);

    /**
     * Como a linha se identifica, no mesmo formato de {@link #nome}. Por padrão é a coluna do nome; o feriado junta nome
     * e data, porque "Carnaval" se repete a cada ano.
     */
    protected String identificacao(Map<String, String> c) {
        return vazio(c.get(campoNome()));
    }

    /** Ordem em que as linhas são processadas e gravadas */
    protected List<Planilha.Linha> ordenar(List<Planilha.Linha> linhas) {
        return linhas;
    }

    /** Consequência de retirar, mostrada na prévia */
    protected String aviso(E e) {
        return null;
    }

    /** Nome como chave de busca: ignora maiúsculas e espaços a mais */
    protected String chave(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private record Plano<V>(List<V> gravar, PlanilhaVOs.Previa previa, Map<Long, Object> ausentes) {
    }

    public PlanilhaVOs.Previa analisar(InputStream arquivo) {
        return planejar(arquivo).previa();
    }

    @Transactional(rollbackFor = Exception.class)
    public PlanilhaVOs.Resultado aplicar(InputStream arquivo, Collection<Long> retirarIds, Long userId) {
        Plano<V> plano = planejar(arquivo);
        plano.gravar().forEach(this::gravar);
        List<String> retirados = new ArrayList<>();
        if (retirarIds != null) {
            // só sai o que a análise feita agora aponta como ausente: um id qualquer na requisição é ignorado
            plano.previa().getAusentes().stream().filter(i -> retirarIds.contains(i.getId())).forEach(i -> {
                @SuppressWarnings("unchecked")
                E e = (E) plano.ausentes().get(i.getId());
                retirar(e);
                retirados.add(i.getNome());
            });
        }
        PlanilhaVOs.Resultado r = new PlanilhaVOs.Resultado();
        r.setAdicionados(plano.previa().getNovos().size());
        r.setAtualizados(plano.previa().getAlterados().size());
        r.setRemovidos(retirados.size());
        r.setSemMudanca(plano.previa().getSemMudanca());
        r.setRecusados(plano.previa().getRecusados());
        auditoriaService.registrar("itsm.importar_" + recurso(), userId, null, Map.of("adicionados", r.getAdicionados(),
                "atualizados", r.getAtualizados(), "retirados", retirados, "recusados", r.getRecusados()));
        return r;
    }

    private Plano<V> planejar(InputStream arquivo) {
        List<Planilha.Linha> linhas = ordenar(ler(arquivo));
        List<E> todos = existentes();
        Map<String, List<E>> porNome = todos.stream().collect(Collectors.groupingBy(e -> chave(nome(e))));
        Plano<V> plano = new Plano<>(new ArrayList<>(), new PlanilhaVOs.Previa(), new LinkedHashMap<>());
        // quem aparece em linha recusada também conta como presente: um erro de digitação não pode virar desativação
        Set<Long> presentes = new HashSet<>();
        Set<String> vistos = new HashSet<>();
        Set<String> novos = new HashSet<>();
        for (Planilha.Linha l : linhas) {
            try {
                String nome = identificacao(l.campos());
                if (nome == null) {
                    throw new IllegalArgumentException("informe " + colunaNome().toLowerCase(Locale.ROOT));
                }
                List<E> achados = porNome.getOrDefault(chave(nome), List.of());
                achados.forEach(e -> presentes.add(id(e)));
                if (achados.size() > 1) {
                    throw new IllegalArgumentException("há " + achados.size() + " cadastros com o nome \"" + nome + "\"");
                }
                if (!vistos.add(chave(nome))) {
                    throw new IllegalArgumentException("\"" + nome + "\" aparece mais de uma vez no arquivo");
                }
                E atual = achados.isEmpty() ? null : achados.get(0);
                V vo = montar(l.campos(), atual, novos);
                validar(vo);
                List<PlanilhaVOs.Mudanca> mudancas = mudancas(atual, vo);
                if (atual == null) {
                    plano.previa().getNovos().add(item(null, nome, mudancas, null));
                    plano.gravar().add(vo);
                    novos.add(chave(nome));
                } else if (mudancas.isEmpty()) {
                    plano.previa().setSemMudanca(plano.previa().getSemMudanca() + 1);
                } else {
                    plano.previa().getAlterados().add(item(id(atual), nome(atual), mudancas, null));
                    plano.gravar().add(vo);
                }
            } catch (ServiceException | IllegalArgumentException e) {
                plano.previa().setRecusados(plano.previa().getRecusados() + 1);
                if (plano.previa().getErros().size() < MAX_ERROS) {
                    plano.previa().getErros().add("Linha " + l.numero() + ": " + e.getMessage());
                }
            }
        }
        todos.stream().filter(e -> retiravel(e) && !presentes.contains(id(e))).forEach(e -> {
            plano.previa().getAusentes().add(item(id(e), nome(e), List.of(), aviso(e)));
            plano.ausentes().put(id(e), e);
        });
        return plano;
    }

    /** Arquivo cortado ou vazio faria tudo parecer ausente: esses são recusados inteiros. */
    private List<Planilha.Linha> ler(InputStream arquivo) {
        List<Planilha.Linha> linhas;
        try {
            linhas = Planilha.ler(arquivo, titulos(), campoNome(), MAX_LINHAS + 1);
        } catch (IOException e) {
            throw exception(PLANILHA_INVALIDA, "envie um arquivo .xlsx com a coluna " + colunaNome());
        }
        if (linhas.size() > MAX_LINHAS) {
            throw exception(PLANILHA_INVALIDA, "o limite é de " + MAX_LINHAS + " linhas");
        }
        if (linhas.isEmpty()) {
            throw exception(PLANILHA_INVALIDA, "o arquivo não tem nenhuma linha preenchida");
        }
        return linhas;
    }

    /** Pela tela, o Spring já validou; a planilha passa pelas mesmas regras aqui. */
    private void validar(V vo) {
        Set<ConstraintViolation<V>> erros = validator.validate(vo);
        if (!erros.isEmpty()) {
            ConstraintViolation<V> e = erros.iterator().next();
            throw new IllegalArgumentException(e.getPropertyPath() + ": " + e.getMessage());
        }
    }

    private static PlanilhaVOs.Item item(Long id, String nome, List<PlanilhaVOs.Mudanca> mudancas, String aviso) {
        PlanilhaVOs.Item i = new PlanilhaVOs.Item();
        i.setId(id);
        i.setNome(nome);
        i.setMudancas(mudancas);
        i.setAviso(aviso);
        return i;
    }

    // ---------------------------------------------------------------- ajudas para as subclasses

    protected static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Valor da coluna, ou o atual quando a coluna não veio no arquivo */
    protected static String texto(Map<String, String> c, String campo, String atual) {
        return c.containsKey(campo) ? vazio(c.get(campo)) : atual;
    }

    /** Sim/não; em branco ou coluna ausente mantém o atual (ou o padrão, no registro novo) */
    protected static Boolean simNao(Map<String, String> c, String campo, Boolean atual, boolean padrao) {
        String v = vazio(c.get(campo));
        if (v == null) {
            return atual == null ? padrao : atual;
        }
        return Planilha.lerSimNao(v);
    }

    /** "Ativa"/"Inativa" (ou sim/não); em branco mantém */
    protected static Boolean situacao(Map<String, String> c, String campo, Boolean atual) {
        String v = vazio(c.get(campo));
        if (v == null) {
            return atual == null ? Boolean.TRUE : atual;
        }
        String t = Planilha.titulo(v);
        if (t.startsWith("inativ") || t.startsWith("desativ")) {
            return false;
        }
        if (t.startsWith("ativ")) {
            return true;
        }
        return Planilha.lerSimNao(v);
    }

    protected static Integer inteiro(Map<String, String> c, String campo, Integer atual, String rotulo) {
        String v = vazio(c.get(campo));
        if (v == null) {
            return atual;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(rotulo + " deve ser um número inteiro em vez de \"" + v + "\"");
        }
    }

    private static final java.time.format.DateTimeFormatter DATA = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<java.time.format.DateTimeFormatter> DATAS_ACEITAS = List.of(
            java.time.format.DateTimeFormatter.ofPattern("d/M/uuuu"), java.time.format.DateTimeFormatter.ISO_LOCAL_DATE);

    protected static String data(java.time.LocalDate d) {
        return d == null ? null : d.format(DATA);
    }

    /** 17/02/2026, 7/2/2026 ou 2026-02-17; com hora junto (célula de data e hora), a hora é ignorada */
    protected static java.time.LocalDate data(String valor, String rotulo) {
        String v = vazio(valor);
        if (v == null) {
            return null;
        }
        String soData = v.split("\\s+")[0];
        for (java.time.format.DateTimeFormatter f : DATAS_ACEITAS) {
            try {
                return java.time.LocalDate.parse(soData, f);
            } catch (java.time.format.DateTimeParseException e) {
                // tenta o próximo formato
            }
        }
        throw new IllegalArgumentException(rotulo + " deve ser uma data como 17/02/2026 em vez de \"" + v + "\"");
    }

    protected static String ativa(Boolean ativo) {
        return Boolean.FALSE.equals(ativo) ? "Inativa" : "Ativa";
    }

    protected static void comparar(List<PlanilhaVOs.Mudanca> mudancas, String campo, Object de, Object para) {
        String a = de == null ? null : vazio(String.valueOf(de));
        String b = para == null ? null : vazio(String.valueOf(para));
        if (!Objects.equals(a, b)) {
            mudancas.add(new PlanilhaVOs.Mudanca(campo, a, b));
        }
    }

    protected static void compararSimNao(List<PlanilhaVOs.Mudanca> mudancas, String campo, Boolean de, Boolean para, boolean novo) {
        comparar(mudancas, campo, novo ? null : Planilha.simNao(de), Planilha.simNao(para));
    }

}
