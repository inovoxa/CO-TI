package cn.iocoder.yudao.module.inventario.dominio;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Como achar, na árvore SNMP de um telefone, o OID que guarda o número (ramal), o nº de série, o modelo exato ou o
 * firmware. Cada fabricante põe
 * isso num lugar da MIB própria; em vez de uma tabela fixa por fabricante, o OID é aprendido: num aparelho cujo ramal
 * já se sabe (digitado ou da planilha da central), procura-se o OID que devolve esse valor. Os outros aparelhos do
 * mesmo modelo passam a ser lidos por ele. Sem rede aqui: o serviço faz a leitura e chama estas regras.
 */
public final class OidTelefone {

    public static final String NUMERO = "numero";
    public static final String SERIE = "serie";
    /** Modelo exato (9608G, J139), quando a descrição SNMP é genérica ("Avaya Phone") */
    public static final String MODELO = "modelo";
    public static final String FIRMWARE = "firmware";
    public static final List<String> CAMPOS = List.of(NUMERO, SERIE, MODELO, FIRMWARE);

    /** Rota padrão (RFC 1213 ipRouteNextHop do destino 0.0.0.0): o gateway do aparelho */
    public static final String GATEWAY = "1.3.6.1.2.1.4.21.1.7.0.0.0.0";
    /** Onde procurar: a parte dos fabricantes (enterprises) */
    public static final String RAIZ_FABRICANTES = "1.3.6.1.4.1";

    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");
    private static final Pattern OID = Pattern.compile("^1\\.3\\.6\\.1(\\.\\d{1,10}){1,60}$");
    /** "sip:2031@10.0.0.5", "2031@pabx", "<sip:+551633012031@...>", "tel:+55 16 3301-2031": fica a parte do usuário */
    private static final Pattern URI_SIP = Pattern.compile("(?i)^<?(?:sips?:|tel:)?([^@<>]+?)(?:@[^>\\s]*)?>?$");
    /** Número de telefone como o aparelho mostra: dígitos, + na frente, espaço, ponto, hífen e parênteses */
    private static final Pattern NUMERO_TELEFONE = Pattern.compile("^\\+?[0-9 ().\\-]{2,40}$");
    /** Cabe na coluna do ramal (varchar 20) */
    static final int MAXIMO_NUMERO = 20;
    /** A partir de quantos dígitos é número completo (com prefixo/DDD), não só o ramal */
    public static final int DIGITOS_NUMERO_COMPLETO = 8;

    private OidTelefone() {
    }

    /** Chave do modelo: minúsculo, sem espaços repetidos. Nulo se não há modelo. */
    public static String chaveModelo(String modelo) {
        if (modelo == null || modelo.isBlank()) {
            return null;
        }
        return modelo.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /**
     * O modelo guardado no telefone, se é mais preciso que o que o aparelho informa (digitado pela equipe ou lido pelo
     * OID do modelo exato): é ele que fica, e não o genérico da descrição SNMP. Nulo se é o mesmo que o aparelho diz.
     *
     * @param guardado         o campo modelo do telefone
     * @param guardadoAparelho o que o aparelho informava quando o modelo foi guardado (nulo se nunca foi lido)
     * @param doAparelho       o que o aparelho informa agora
     */
    public static String modeloMaisPreciso(String guardado, String guardadoAparelho, String doAparelho) {
        String g = chaveModelo(guardado), d = chaveModelo(doAparelho);
        if (g == null || d == null || g.equals(d)) {
            return null;
        }
        // outro aparelho no lugar (o que ele informa mudou): o guardado era do anterior
        String ga = chaveModelo(guardadoAparelho);
        return ga == null || ga.equals(d) ? guardado.strip() : null;
    }

    public static boolean oidValido(String oid) {
        return oid != null && OID.matcher(oid.strip()).matches();
    }

    /**
     * O valor do campo a partir do que o OID devolveu: no número, o número de telefone como o aparelho informa (a
     * parte do usuário de um endereço SIP: "sip:+551633012031@pabx" → "+551633012031"; "(16) 3301-2031" fica assim);
     * na série, o texto. Nulo se não parece o campo (vazio, zero, genérico).
     */
    public static String extrair(String campo, String valor) {
        if (valor == null) {
            return null;
        }
        String v = valor.strip();
        if (v.isEmpty() || v.length() > 100) {
            return null;
        }
        if (NUMERO.equals(campo)) {
            Matcher m = URI_SIP.matcher(v);
            if (!m.matches()) {
                return null;
            }
            String n = m.group(1).strip().replaceAll("\\s+", " ");
            String digitos = n.replaceAll("[^0-9]", "");
            if (!NUMERO_TELEFONE.matcher(n).matches() || digitos.length() < 2 || digitos.chars().allMatch(c -> c == '0')) {
                return null;
            }
            // não cabe formatado: só os dígitos (com o + do internacional)
            return n.length() <= MAXIMO_NUMERO ? n : (n.startsWith("+") ? "+" : "") + digitos.substring(0, Math.min(digitos.length(), MAXIMO_NUMERO - 1));
        }
        return Normalizacao.generico(v) || v.chars().allMatch(c -> c == '0') ? null : v;
    }

    /**
     * O valor lido bate com o conhecido? Número: mesmos dígitos, ou o número completo do aparelho termina com o ramal
     * conhecido (ramal 2031, número 16 3301-2031); série: mesmo texto, sem diferença de maiúscula.
     */
    public static boolean bate(String campo, String lido, String conhecido) {
        String a = extrair(campo, lido);
        if (a == null || conhecido == null || conhecido.isBlank()) {
            return false;
        }
        if (NUMERO.equals(campo)) {
            String b = conhecido.replaceAll("[^0-9]", "");
            String d = a.replaceAll("[^0-9]", "");
            return !b.isEmpty() && (d.equals(b)
                    || b.length() >= 3 && d.length() >= DIGITOS_NUMERO_COMPLETO && d.length() > b.length() && d.endsWith(b));
        }
        if (MODELO.equals(campo) || FIRMWARE.equals(campo)) {
            // "9608 G" = "9608G"; "v6.8.5" = "6.8.5"
            return texto(a).equals(texto(conhecido));
        }
        return a.equalsIgnoreCase(conhecido.strip());
    }

    private static String texto(String s) {
        return s.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", "").replaceFirst("^v(?=\\d)", "");
    }

    /**
     * OIDs da árvore lida cujo valor é o conhecido: no número, primeiro os que trazem o número completo (mais dígitos),
     * que é o que a tela mostra; depois na ordem da árvore. Nenhum se o valor é curto demais para não ser coincidência
     * (um ramal de 1 dígito bate com qualquer contador).
     *
     * @param arvore OID completo → valor
     */
    public static List<String> candidatos(String campo, Map<String, String> arvore, String conhecido) {
        if (conhecido == null || (NUMERO.equals(campo) ? conhecido.replaceAll("[^0-9]", "").length() < 3 : conhecido.strip().length() < 4)) {
            return List.of();
        }
        List<String> l = new ArrayList<>();
        Comparator<Map.Entry<String, String>> ordem = Map.Entry.comparingByKey(OidTelefone::compararOid);
        if (NUMERO.equals(campo)) {
            ordem = Comparator.<Map.Entry<String, String>>comparingInt(e -> -digitos(e.getValue())).thenComparing(ordem);
        }
        arvore.entrySet().stream().filter(e -> bate(campo, e.getValue(), conhecido)).sorted(ordem).forEach(e -> l.add(e.getKey()));
        return l;
    }

    /**
     * Junta o que já se sabia com o deste aparelho: fica o que bateu nos dois. Se nada bate nos dois (o anterior foi
     * coincidência, ou a equipe digitou um ramal errado lá), recomeça pelo deste.
     */
    public static List<String> juntar(List<String> anteriores, List<String> deste) {
        if (anteriores == null || anteriores.isEmpty()) {
            return deste;
        }
        List<String> l = anteriores.stream().filter(deste::contains).toList();
        return l.isEmpty() ? deste : l;
    }

    /** Candidatos guardados (um por linha) */
    public static List<String> lerCandidatos(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.split("\\R")).map(String::strip).filter(OidTelefone::oidValido).toList();
    }

    /** Até 20 candidatos, um por linha (o primeiro é o usado) */
    public static String guardarCandidatos(List<String> l) {
        return l.isEmpty() ? null : String.join("\n", l.subList(0, Math.min(20, l.size())));
    }

    /** O gateway lido é um IPv4 de verdade (não 0.0.0.0 nem 255.x) */
    public static String gateway(String valor) {
        if (valor == null) {
            return null;
        }
        Matcher m = IPV4.matcher(valor.strip());
        if (!m.matches()) {
            return null;
        }
        for (int i = 1; i <= 4; i++) {
            if (Integer.parseInt(m.group(i)) > 255) {
                return null;
            }
        }
        int primeiro = Integer.parseInt(m.group(1));
        return primeiro == 0 || primeiro >= 224 || primeiro == 127 ? null : valor.strip();
    }

    private static int digitos(String valor) {
        String n = extrair(NUMERO, valor);
        return n == null ? 0 : n.replaceAll("[^0-9]", "").length();
    }

    /** Ordem numérica de OID (1.3.6.1.4.1.9 antes de 1.3.6.1.4.1.10) */
    static int compararOid(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            int c = Long.compare(Long.parseLong(x[i]), Long.parseLong(y[i]));
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(x.length, y.length);
    }

}
