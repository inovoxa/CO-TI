package cn.iocoder.yudao.module.inventario.dominio;

import java.util.ArrayList;
import java.util.List;

/**
 * Nota de segurança de um computador, de 0 a 100, sem banco: começa em 100 e perde pontos por cada risco que o CO-TI
 * conhece. Cada risco conta uma vez, por mais programas que caiam nele.
 */
public final class NotaSeguranca {

    public static final int BOA = 80;
    public static final int CRITICA = 50;

    /** Um risco e quanto ele tira da nota. */
    public enum Risco {
        ANTIVIRUS_AUSENTE("Antivírus ausente", 30),
        ANTIVIRUS_DESATUALIZADO("Antivírus desatualizado", 20),
        SISTEMA_SEM_SUPORTE("Sistema operacional sem suporte", 25),
        SOFTWARE_SUSPEITO("Software suspeito ou não autorizado", 30),
        SOFTWARE_SEM_SUPORTE("Software sem suporte do fabricante", 15),
        SOFTWARE_DESATUALIZADO("Software desatualizado", 10),
        SEM_COMUNICACAO("Sem comunicação há mais de 30 dias", 10);

        public final String rotulo;
        public final int peso;

        Risco(String rotulo, int peso) {
            this.rotulo = rotulo;
            this.peso = peso;
        }
    }

    /** O que se sabe do computador. */
    public record Fatos(String antivirus, boolean comAgente, boolean sistemaSemSuporte, boolean suspeito, boolean softwareSemSuporte,
                        boolean softwareDesatualizado, boolean semComunicacao) {
    }

    private NotaSeguranca() {
    }

    public static List<Risco> riscos(Fatos f) {
        List<Risco> l = new ArrayList<>();
        // antivírus e comunicação só fazem sentido em máquina com agente
        if (f.comAgente() && "ausente".equals(f.antivirus())) {
            l.add(Risco.ANTIVIRUS_AUSENTE);
        } else if (f.comAgente() && "desatualizado".equals(f.antivirus())) {
            l.add(Risco.ANTIVIRUS_DESATUALIZADO);
        }
        if (f.sistemaSemSuporte()) {
            l.add(Risco.SISTEMA_SEM_SUPORTE);
        }
        if (f.suspeito()) {
            l.add(Risco.SOFTWARE_SUSPEITO);
        }
        if (f.softwareSemSuporte()) {
            l.add(Risco.SOFTWARE_SEM_SUPORTE);
        }
        if (f.softwareDesatualizado()) {
            l.add(Risco.SOFTWARE_DESATUALIZADO);
        }
        if (f.comAgente() && f.semComunicacao()) {
            l.add(Risco.SEM_COMUNICACAO);
        }
        return l;
    }

    public static int nota(List<Risco> riscos) {
        return Math.max(0, 100 - riscos.stream().mapToInt(r -> r.peso).sum());
    }

    /** boa | atencao | critica */
    public static String faixa(int nota) {
        return nota >= BOA ? "boa" : nota >= CRITICA ? "atencao" : "critica";
    }

}
