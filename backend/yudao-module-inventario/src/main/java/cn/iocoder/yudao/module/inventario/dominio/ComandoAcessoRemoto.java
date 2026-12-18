package cn.iocoder.yudao.module.inventario.dominio;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Como cada programa de acesso remoto é chamado pelo lançador do técnico. O servidor monta a lista de argumentos e o
 * lançador só executa o programa que ele mesmo tem configurado para aquela chave: o CTI escolhe o programa pela chave,
 * nunca pelo caminho do executável.
 * <p>
 * Endereço, porta e usuário são conferidos aqui, para não haver como enfiar outro argumento na linha de comando.
 */
public final class ComandoAcessoRemoto {

    public enum Programa {
        TIGHTVNC("tightvnc", "TightVNC", 5900, false, true),
        REALVNC("realvnc", "RealVNC Viewer", 5900, false, false),
        ULTRAVNC("ultravnc", "UltraVNC", 5900, false, true),
        ASPIA("aspia", "Aspia", 8050, true, true),
        RUSTDESK("rustdesk", "RustDesk", 21118, false, true),
        RDP("rdp", "Área de Trabalho Remota (RDP)", 3389, true, true);

        public final String chave;
        public final String rotulo;
        public final int portaPadrao;
        /** O programa precisa do nome de usuário (no cofre) além da senha */
        public final boolean pedeUsuario;
        /** Recebe a senha do lançador; o RealVNC Viewer não aceita senha em texto e pede na tela */
        public final boolean aceitaSenha;

        Programa(String chave, String rotulo, int portaPadrao, boolean pedeUsuario, boolean aceitaSenha) {
            this.chave = chave;
            this.rotulo = rotulo;
            this.portaPadrao = portaPadrao;
            this.pedeUsuario = pedeUsuario;
            this.aceitaSenha = aceitaSenha;
        }

        public static Optional<Programa> de(String chave) {
            String c = chave == null ? "" : chave.trim().toLowerCase(Locale.ROOT);
            return Arrays.stream(values()).filter(p -> p.chave.equals(c) || p.rotulo.equalsIgnoreCase(chave == null ? "" : chave.trim()))
                    .findFirst();
        }
    }

    /** IPv4, IPv6 entre colchetes ou não, nome de máquina, ou o ID numérico do RustDesk */
    private static final Pattern ENDERECO = Pattern.compile("^[0-9A-Za-z][0-9A-Za-z.\\-:\\[\\]]{0,99}$");
    /** Usuário de login: sem espaço, aspas nem caracteres que a linha de comando interprete */
    private static final Pattern USUARIO = Pattern.compile("^[\\p{L}0-9._@\\\\\\-]{1,100}$");

    /** O que o lançador recebe: o programa, os argumentos prontos e, no RDP, a credencial à parte (vai pelo cmdkey). */
    public record Comando(String programa, List<String> argumentos, String rdpUsuario, String rdpSenha, String alvo) {
    }

    /** Roteador do Aspia, quando a rede usa um */
    public record Roteador(String endereco, int porta, String usuario, String senha) {
    }

    private ComandoAcessoRemoto() {
    }

    public static boolean enderecoValido(String e) {
        return e != null && ENDERECO.matcher(e.trim()).matches();
    }

    public static boolean usuarioValido(String u) {
        return u != null && USUARIO.matcher(u.trim()).matches();
    }

    public static boolean portaValida(Integer p) {
        return p != null && p > 0 && p <= 65535;
    }

    /**
     * @param porta    nula usa a padrão do programa
     * @param usuario  pode ser nulo nos programas que só pedem senha
     * @param senha    pode ser nula (o programa então pede na tela)
     * @param roteador só no Aspia; pode ser nulo
     */
    public static Comando montar(Programa programa, String endereco, Integer porta, String usuario, String senha, Roteador roteador) {
        String host = endereco == null ? "" : endereco.trim();
        if (!enderecoValido(host)) {
            throw new IllegalArgumentException("endereço inválido: " + host);
        }
        int p = porta == null ? programa.portaPadrao : porta;
        if (!portaValida(p)) {
            throw new IllegalArgumentException("porta inválida: " + porta);
        }
        if (usuario != null && !usuario.isBlank() && !usuarioValido(usuario)) {
            throw new IllegalArgumentException("usuário com caracteres não aceitos");
        }
        if (senha != null && (senha.indexOf('\n') >= 0 || senha.indexOf('\r') >= 0 || senha.indexOf('\0') >= 0)) {
            throw new IllegalArgumentException("senha com quebra de linha");
        }
        List<String> a = new ArrayList<>();
        switch (programa) {
            case TIGHTVNC -> {
                a.add("-host=" + host);
                a.add("-port=" + p);
                if (temTexto(senha)) {
                    a.add("-password=" + senha);
                }
                a.add("-scale=auto");
            }
            case REALVNC -> a.add(host + "::" + p);
            case ULTRAVNC -> {
                a.add(host + "::" + p);
                if (temTexto(senha)) {
                    a.add("-password");
                    a.add(senha);
                }
                a.add("-autoscaling");
            }
            case ASPIA -> {
                a.addAll(List.of("--address", host, "--port", String.valueOf(p)));
                if (temTexto(usuario)) {
                    a.addAll(List.of("--username", usuario.trim()));
                }
                if (temTexto(senha)) {
                    a.addAll(List.of("--password", senha));
                }
                a.addAll(List.of("--session-type", "desktop-manage", "--clipboard", "1", "--codec", "vp8",
                        "--desktop-effects", "1", "--desktop-wallpaper", "1"));
                if (roteador != null && temTexto(roteador.endereco())) {
                    if (!enderecoValido(roteador.endereco()) || !portaValida(roteador.porta())) {
                        throw new IllegalArgumentException("roteador do Aspia inválido");
                    }
                    a.addAll(List.of("--router-address", roteador.endereco().trim(), "--router-port", String.valueOf(roteador.porta())));
                    if (temTexto(roteador.usuario())) {
                        if (!usuarioValido(roteador.usuario())) {
                            throw new IllegalArgumentException("usuário do roteador com caracteres não aceitos");
                        }
                        a.addAll(List.of("--router-username", roteador.usuario().trim()));
                    }
                    if (temTexto(roteador.senha())) {
                        a.addAll(List.of("--router-password", roteador.senha()));
                    }
                }
            }
            case RUSTDESK -> {
                // acesso direto por IP precisa da opção "Permitir acesso direto por IP" no RustDesk da máquina
                a.add("--connect");
                a.add(p == programa.portaPadrao ? host : host + ":" + p);
                if (temTexto(senha)) {
                    a.add("--password");
                    a.add(senha);
                }
            }
            case RDP -> {
                String alvo = p == programa.portaPadrao ? host : host + ":" + p;
                a.add("/v:" + alvo);
                return new Comando(programa.chave, a, temTexto(usuario) ? usuario.trim() : null, senha, host);
            }
        }
        return new Comando(programa.chave, a, null, null, host);
    }

    private static boolean temTexto(String s) {
        return s != null && !s.isBlank();
    }

}
