package cn.iocoder.yudao.module.inventario.dominio;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Fabricante pelo começo do MAC (OUI), para reconhecer telefones IP que a descoberta de rede acha sem agente e sem
 * SNMP. A tabela ({@code inventario/fabricantes-mac.tsv}) só tem fabricantes de telefonia; o tipo sugerido vem vazio
 * quando o fabricante também faz outros equipamentos (Intelbras, Nortel...).
 */
public final class FabricanteMac {

    public record Info(String fabricante, String tipo) {
    }

    private static final Pattern PREFIXO = Pattern.compile("^[0-9A-F]{2}(:[0-9A-F]{2}){2}$");
    private static final Map<String, Info> TABELA = carregar();

    private FabricanteMac() {
    }

    /** Fabricante e tipo sugerido do MAC; null se o prefixo não está na tabela. */
    public static Info de(String mac) {
        String p = prefixo(mac);
        return p == null ? null : TABELA.get(p);
    }

    /** Prefixos (formato AA:BB:CC) cujo tipo sugerido é este. Sempre validados, podem ir direto num SQL. */
    public static List<String> prefixosDoTipo(String tipo) {
        return TABELA.entrySet().stream().filter(e -> tipo.equals(e.getValue().tipo())).map(Map.Entry::getKey).sorted().toList();
    }

    static String prefixo(String mac) {
        if (mac == null) {
            return null;
        }
        String m = mac.trim().toUpperCase(Locale.ROOT).replace('-', ':');
        if (m.length() < 8) {
            return null;
        }
        String p = m.substring(0, 8);
        return PREFIXO.matcher(p).matches() ? p : null;
    }

    private static Map<String, Info> carregar() {
        Map<String, Info> t = new HashMap<>();
        try (InputStream in = FabricanteMac.class.getResourceAsStream("/inventario/fabricantes-mac.tsv")) {
            if (in == null) {
                return Map.of();
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#")) {
                    continue;
                }
                String[] c = l.split("\t", -1);
                if (c.length >= 2 && PREFIXO.matcher(c[0]).matches() && !c[1].isBlank()) {
                    t.put(c[0], new Info(c[1].trim(), c.length > 2 && !c[2].isBlank() ? c[2].trim() : null));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Collections.unmodifiableMap(t);
    }

}
