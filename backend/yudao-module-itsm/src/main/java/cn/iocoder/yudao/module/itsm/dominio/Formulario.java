package cn.iocoder.yudao.module.itsm.dominio;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Definição e validação de formulário do catálogo (GLPI: Glpi\Form — seções, perguntas, validação), sem banco.
 *
 * <p>Formato compatível com o formularios_definicoes.json do projeto anterior: tipos text, textarea, email,
 * number, date, select, radios, regex e location; "regex" no estilo JavaScript (/expressão/flags).
 *
 * <p>Tipo do CO-TI: "usuario", o login de rede de uma pessoa (no portal, lista com busca). Aqui só se confere o
 * formato; se a conta existe, quem confere é o serviço, que tem o banco.
 *
 * <p>Tipo do CO-TI: "multipla", várias opções, gravadas separadas por "; ". Uma pergunta com "visivelSe" só vale quando
 * as condições casam: oculta, não é obrigatória e a resposta é descartada, inclusive se vier no envio.
 *
 * <p>Tipos do CO-TI: "cpf" (confere os dígitos verificadores e guarda só os 11 números), "aprovador" (no portal, lista
 * de quem tem o papel Aprovador; guarda o e-mail, como uma pergunta de e-mail) e "sistema" (no portal, lista do
 * cadastro de sistemas; aqui só o tamanho, o serviço confere se o sistema existe). "confirmar" numa pergunta de e-mail
 * faz o portal pedir o e-mail duas vezes.
 *
 * <p>Tipos do CO-TI: "cns" (Cartão Nacional de Saúde, com o dígito conferido; guarda os 15 números) e "ocupacao" (no
 * portal, lista do cadastro de ocupações/CBO; o serviço confere). "location" é, no portal, a lista de Unidades e
 * endereços; o serviço confere o nome.
 *
 * <p>Condições sobre perguntas de cadastro casam também com os marcadores da opção escolhida (ver {@link Marcadores}):
 * um sistema traz "escopo:saude" e, se pedir, "dados_saude"; uma ocupação que pede microárea traz "microarea".
 */
public final class Formulario {

    public static final Set<String> TIPOS = Set.of("text", "textarea", "email", "number", "date", "select", "radios",
            "regex", "location", "usuario", "multipla", "cpf", "aprovador", "sistema", "cns", "ocupacao");
    private static final String SEPARADOR = "; ";
    private static final Pattern NOME = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    /** sAMAccountName (até 20 no AD, folga para UPN) ou DOMINIO\login / login@dominio, que o serviço reduz ao login. */
    private static final Pattern LOGIN = Pattern.compile("^[\\p{L}0-9._\\-]+([\\\\@][\\p{L}0-9._\\-]+)?$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]{1,190}\\.[^@\\s]{2,}$");
    private static final Pattern REGEX_JS = Pattern.compile("^/(.*)/([a-z]*)$", Pattern.DOTALL);
    // STRICT: 31/02 é erro (o padrão do Java "ajustaria" para 28/02)
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);
    private static final int MAX_TEXTO = 500;
    private static final int MAX_TEXTO_LONGO = 10_000;

    /**
     * Marcadores de uma resposta de cadastro (sistema, ocupação), além do próprio valor, para as condições. Quem tem o
     * banco (o serviço) informa; sem banco, nenhum.
     */
    @FunctionalInterface
    public interface Marcadores {
        Marcadores NENHUM = (p, v) -> Set.of();

        Set<String> de(Pergunta p, String valor);
    }

    /** Casa quando a resposta de "campo", pergunta anterior do formulário, tem um dos "valores". */
    public record Condicao(String campo, List<String> valores) {
    }

    /**
     * @param ajuda     texto de apoio abaixo da pergunta
     * @param visivelSe condições (todas precisam casar); vazio = sempre visível
     * @param confirmar pergunta de e-mail: o portal pede para digitar de novo
     */
    public record Pergunta(String name, String label, String type, boolean required, List<String> values, String regex,
                           String ajuda, List<Condicao> visivelSe, Boolean confirmar) {

        public Pergunta(String name, String label, String type, boolean required, List<String> values, String regex) {
            this(name, label, type, required, values, regex, null, null, null);
        }

        public Pergunta(String name, String label, String type, boolean required, List<String> values, String regex,
                        String ajuda, List<Condicao> visivelSe) {
            this(name, label, type, required, values, regex, ajuda, visivelSe, null);
        }

        /** O fluxo do WhatsApp pergunta uma coisa de cada vez e não trata múltipla escolha (as condições, sim). */
        public boolean soNoPortal() {
            return "multipla".equals(type);
        }
    }

    public record Secao(String nome, List<Pergunta> perguntas) {
    }

    public record Definicao(List<Secao> secoes) {
        public List<Pergunta> perguntas() {
            return secoes.stream().flatMap(s -> s.perguntas().stream()).toList();
        }
    }

    public record Resultado(Map<String, String> respostas, Map<String, String> erros) {
        public boolean valido() {
            return erros.isEmpty();
        }
    }

    private Formulario() {
    }

    /** Erros na própria definição (feita pelo administrador ou importada). */
    public static List<String> validarDefinicao(Definicao d) {
        List<String> erros = new ArrayList<>();
        if (d == null || d.secoes() == null || d.secoes().isEmpty()) {
            return List.of("O formulário precisa de pelo menos uma seção");
        }
        Set<String> nomes = new HashSet<>();
        Set<String> anteriores = new HashSet<>();
        for (Pergunta p : d.perguntas()) {
            if (p.name() == null || !NOME.matcher(p.name()).matches()) {
                erros.add("Nome de pergunta inválido (use minúsculas, números e _): " + p.name());
            } else if (!nomes.add(p.name())) {
                erros.add("Pergunta repetida: " + p.name());
            }
            if (p.label() == null || p.label().isBlank()) {
                erros.add("Pergunta sem texto: " + p.name());
            }
            if (!TIPOS.contains(p.type())) {
                erros.add("Tipo desconhecido na pergunta " + p.name() + ": " + p.type());
            }
            if (("select".equals(p.type()) || "radios".equals(p.type()) || "multipla".equals(p.type()))
                    && (p.values() == null || p.values().isEmpty())) {
                erros.add("A pergunta " + p.name() + " precisa de opções");
            }
            if ("multipla".equals(p.type()) && p.values() != null && p.values().stream().anyMatch(v -> v.contains(";"))) {
                erros.add("As opções da pergunta " + p.name() + " não podem ter ponto e vírgula");
            }
            if (p.visivelSe() != null) {
                for (Condicao c : p.visivelSe()) {
                    // só pergunta anterior: assim não há ciclo e a visibilidade se resolve em uma passada
                    if (c == null || c.campo() == null || !anteriores.contains(c.campo())) {
                        erros.add("A pergunta " + p.name() + " depende de uma pergunta que não vem antes dela");
                    } else if (c.valores() == null || c.valores().isEmpty()) {
                        erros.add("A condição da pergunta " + p.name() + " precisa de valores");
                    }
                }
            }
            anteriores.add(p.name());
            if ("regex".equals(p.type()) && compilar(p.regex()) == null) {
                erros.add("Expressão regular inválida na pergunta " + p.name());
            }
        }
        if (d.perguntas().isEmpty()) {
            erros.add("O formulário precisa de pelo menos uma pergunta");
        }
        return erros;
    }

    /** Valida e normaliza as respostas; perguntas que não existem no formulário são descartadas. */
    public static Resultado validar(Definicao d, Map<String, ?> entrada) {
        return validar(d, entrada, Marcadores.NENHUM);
    }

    /** Idem, com os marcadores das respostas de cadastro para as condições. */
    public static Resultado validar(Definicao d, Map<String, ?> entrada, Marcadores marcadores) {
        Map<String, String> ok = new LinkedHashMap<>();
        Map<String, String> erros = new LinkedHashMap<>();
        Map<String, Pergunta> porNome = new HashMap<>();
        d.perguntas().forEach(p -> porNome.putIfAbsent(p.name(), p));
        for (Pergunta p : d.perguntas()) {
            if (!visivel(p, ok, porNome, marcadores)) {
                continue;
            }
            String v = texto(entrada == null ? null : entrada.get(p.name()));
            if (v.isEmpty()) {
                if (p.required()) {
                    erros.put(p.name(), "Obrigatório");
                }
                continue;
            }
            String erro = erro(p, v);
            if (erro != null) {
                erros.put(p.name(), erro);
            } else {
                ok.put(p.name(), normalizar(p, v));
            }
        }
        return new Resultado(ok, erros);
    }

    /** Lista (vinda da tela) vira texto separado, sem itens vazios. */
    private static String texto(Object bruto) {
        if (bruto instanceof Collection<?> lista) {
            return lista.stream().filter(Objects::nonNull).map(x -> String.valueOf(x).trim()).filter(x -> !x.isEmpty())
                    .distinct().collect(java.util.stream.Collectors.joining(SEPARADOR));
        }
        return bruto == null ? "" : String.valueOf(bruto).trim();
    }

    /**
     * A pergunta aparece com estas respostas? Pelo WhatsApp, que pergunta uma a uma: as respostas das perguntas
     * anteriores que estão ocultas são ignoradas, como no portal.
     */
    public static boolean visivel(Definicao d, Pergunta p, Map<String, String> respostas, Marcadores marcadores) {
        Map<String, String> visiveis = new LinkedHashMap<>();
        Map<String, Pergunta> porNome = new HashMap<>();
        d.perguntas().forEach(q -> porNome.putIfAbsent(q.name(), q));
        for (Pergunta q : d.perguntas()) {
            if (q.name().equals(p.name())) {
                return visivel(q, visiveis, porNome, marcadores);
            }
            if (visivel(q, visiveis, porNome, marcadores) && respostas.containsKey(q.name())) {
                visiveis.put(q.name(), respostas.get(q.name()));
            }
        }
        return false;
    }

    /** As respostas já validadas das perguntas anteriores decidem; pergunta oculta não tem resposta, e a cadeia cai. */
    private static boolean visivel(Pergunta p, Map<String, String> respostas, Map<String, Pergunta> porNome, Marcadores marcadores) {
        if (p.visivelSe() == null || p.visivelSe().isEmpty()) {
            return true;
        }
        return p.visivelSe().stream().allMatch(c -> {
            String r = respostas.get(c.campo());
            if (r == null || c.valores() == null) {
                return false;
            }
            if (Arrays.stream(r.split(SEPARADOR)).anyMatch(c.valores()::contains)) {
                return true;
            }
            Pergunta origem = porNome.get(c.campo());
            return origem != null && marcadores.de(origem, r).stream().anyMatch(c.valores()::contains);
        });
    }

    private static String erro(Pergunta p, String v) {
        int max = "textarea".equals(p.type()) || "multipla".equals(p.type()) ? MAX_TEXTO_LONGO : MAX_TEXTO;
        if (v.length() > max) {
            return "Texto longo demais (máximo " + max + " caracteres)";
        }
        return switch (p.type()) {
            case "email", "aprovador" -> EMAIL.matcher(v).matches() ? null : "E-mail inválido";
            case "cpf" -> cpfValido(v) ? null : "CPF inválido";
            case "cns" -> cnsValido(v) ? null : "CNS inválido";
            case "number" -> v.matches("^-?\\d{1,15}([.,]\\d{1,6})?$") ? null : "Número inválido";
            case "date" -> data(v) == null ? "Data inválida (use dd/mm/aaaa)" : null;
            case "select", "radios" -> p.values().contains(v) ? null : "Opção inválida";
            case "multipla" -> p.values().containsAll(Arrays.asList(v.split(SEPARADOR))) ? null : "Opção inválida";
            case "usuario" -> v.length() <= 104 && LOGIN.matcher(v).matches() ? null : "Usuário de rede inválido";
            case "regex" -> {
                Pattern r = compilar(p.regex());
                yield r != null && r.matcher(v).find() ? null : "Formato inválido";
            }
            default -> null;
        };
    }

    private static String normalizar(Pergunta p, String v) {
        if ("date".equals(p.type())) {
            return BR.format(data(v));
        }
        if ("email".equals(p.type()) || "aprovador".equals(p.type())) {
            return v.toLowerCase(Locale.ROOT);
        }
        if ("cpf".equals(p.type()) || "cns".equals(p.type())) {
            return digitos(v);
        }
        return v;
    }

    private static String digitos(String v) {
        return v.replaceAll("[\\s.\\-/]", "");
    }

    /**
     * Cartão Nacional de Saúde: 15 números (espaços aceitos). Começando por 1 ou 2, o número vem do PIS e termina com o
     * dígito calculado; por 7, 8 ou 9, a soma ponderada é múltipla de 11.
     */
    static boolean cnsValido(String v) {
        String c = digitos(v);
        if (!c.matches("\\d{15}")) {
            return false;
        }
        char inicio = c.charAt(0);
        if (inicio == '1' || inicio == '2') {
            String pis = c.substring(0, 11);
            int soma = 0;
            for (int i = 0; i < 11; i++) {
                soma += (pis.charAt(i) - '0') * (15 - i);
            }
            int dv = 11 - soma % 11;
            if (dv == 11) {
                dv = 0;
            }
            String esperado;
            if (dv == 10) {
                soma += 2;
                dv = 11 - soma % 11;
                esperado = pis + "001" + dv;
            } else {
                esperado = pis + "000" + dv;
            }
            return esperado.equals(c);
        }
        if (inicio == '7' || inicio == '8' || inicio == '9') {
            int soma = 0;
            for (int i = 0; i < 15; i++) {
                soma += (c.charAt(i) - '0') * (15 - i);
            }
            return soma % 11 == 0;
        }
        return false;
    }

    /** 11 números (pontuação aceita), não todos iguais, com os dois dígitos verificadores certos. */
    static boolean cpfValido(String v) {
        String c = digitos(v);
        if (!c.matches("\\d{11}") || c.chars().distinct().count() == 1) {
            return false;
        }
        for (int dv = 9; dv <= 10; dv++) {
            int soma = 0;
            for (int i = 0; i < dv; i++) {
                soma += (c.charAt(i) - '0') * (dv + 1 - i);
            }
            int resto = soma * 10 % 11 % 10;
            if (resto != c.charAt(dv) - '0') {
                return false;
            }
        }
        return true;
    }

    private static LocalDate data(String v) {
        try {
            return v.contains("/") ? LocalDate.parse(v, BR) : LocalDate.parse(v);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** "/^[0-9]{11}$/" (estilo JavaScript) ou a expressão pura. */
    static Pattern compilar(String regex) {
        if (regex == null || regex.isBlank()) {
            return null;
        }
        try {
            Matcher m = REGEX_JS.matcher(regex.trim());
            if (m.matches()) {
                int flags = m.group(2).contains("i") ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
                return Pattern.compile(m.group(1), flags);
            }
            return Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            return null;
        }
    }

    /** Troca {nome_da_pergunta} pelas respostas (sem HTML). */
    public static String titulo(String modelo, String padrao, Map<String, String> respostas) {
        if (modelo == null || modelo.isBlank()) {
            return padrao;
        }
        Matcher m = Pattern.compile("\\{([a-z][a-z0-9_]*)}").matcher(modelo);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(respostas.getOrDefault(m.group(1), "")));
        }
        m.appendTail(sb);
        String t = sb.toString().trim();
        return t.length() > 255 ? t.substring(0, 255) : t;
    }

    /** Descrição do chamado: tabela "pergunta / resposta", com tudo escapado. */
    public static String descricaoHtml(Definicao d, Map<String, String> respostas) {
        StringBuilder sb = new StringBuilder();
        for (Secao s : d.secoes()) {
            List<Pergunta> respondidas = s.perguntas().stream().filter(p -> respostas.containsKey(p.name())).toList();
            if (respondidas.isEmpty()) {
                continue;
            }
            sb.append("<p><b>").append(escapar(s.nome())).append("</b></p><table><tbody>");
            for (Pergunta p : respondidas) {
                sb.append("<tr><td>").append(escapar(p.label())).append("</td><td>")
                        .append(escapar(respostas.get(p.name()))).append("</td></tr>");
            }
            sb.append("</tbody></table>");
        }
        return sb.toString();
    }

    /** A mesma definição sem campos obrigatórios: pedido de outro sistema traz só o que aquele sistema conhece. */
    public static Definicao semObrigatorios(Definicao d) {
        return new Definicao(d.secoes().stream().map(s -> new Secao(s.nome(), s.perguntas().stream()
                .map(p -> new Pergunta(p.name(), p.label(), p.type(), false, p.values(), p.regex(), p.ajuda(), p.visivelSe(), p.confirmar())).toList())).toList());
    }

    /** Escapa texto para entrar em HTML. */
    public static String escaparHtml(String s) {
        return escapar(s);
    }

    static String escapar(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

}
