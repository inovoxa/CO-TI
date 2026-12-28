package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

public final class SnmpVOs {

    private SnmpVOs() {
    }

    /** Credencial. Os segredos só entram (escrita); na leitura vem só se estão definidos. */
    @Data
    public static class Credencial {
        private Long id;
        @NotBlank
        @Size(max = 100)
        private String nome;
        /** v2c | v3 */
        @NotBlank
        private String versao;
        @Size(max = 200)
        private String comunidade;
        @Size(max = 100)
        private String usuario;
        /** noAuthNoPriv | authNoPriv | authPriv */
        private String nivel;
        /** MD5 | SHA | SHA256 | SHA512 */
        private String authProtocolo;
        @Size(max = 200)
        private String authSenha;
        /** DES | AES | AES256 */
        private String privProtocolo;
        @Size(max = 200)
        private String privSenha;
        @Min(1)
        @Max(65535)
        private Integer porta;
        private Integer ordem;
        private Boolean ativo;
        private boolean comunidadeDefinida;
        private boolean authSenhaDefinida;
        private boolean privSenhaDefinida;
    }

    @Data
    public static class Resultado {
        private String ip;
        private boolean respondeu;
        private String credencial;
        private String nome;
        private String tipo;
        private String fabricante;
        private String modelo;
        private String numeroSerie;
        private String descricao;
        private Long paginas;
        private List<String> suprimentos;
        private int interfaces;
        private Long ativoId;
        private String erro;
    }

    @Data
    public static class Varredura {
        private int alvos;
        private int responderam;
        private int gravados;
        private long duracaoMs;
        /** IPs que vieram de outra fonte (monitores SNMP do Kuma) e não estavam entre os alvos */
        private int externos;
    }

    @Data
    public static class Alvo {
        private String ip;
        private String credencial;
        /** Quando o IP vem de outra fonte: "Kuma prefeitura · SW-CORE" */
        private String origem;
        private Long ativoId;
        private String ativoNome;
        private String ativoTipo;
        private LocalDateTime ultimaTentativa;
        private LocalDateTime ultimaResposta;
        private String erro;
    }

    /** Quantos IPs a varredura consulta e quantos respondem: a lista mostra no máximo 500 */
    @Data
    public static class ResumoAlvos {
        private long total;
        /** Responderam ao menos uma vez */
        private long respondem;
        /** Responderam antes, mas não na última tentativa */
        private long pararam;
        /** Nunca responderam */
        private long mudos;
    }

    /** Faixas que o servidor consulta direto, uma por linha (VLAN de gerência de switches e APs) */
    @Data
    public static class FaixasExtras {
        @Size(max = 4000)
        private String faixas;
        /** Quantos IPs as faixas somam */
        private Integer ips;
        private String alteradoPor;
        private LocalDateTime alteradoEm;
    }

    /** Páginas impressas por mês: meses no formato AAAA-MM (padrão: os últimos 6). */
    @Data
    public static class PaginasReq {
        @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "Mês inicial no formato AAAA-MM")
        private String de;
        @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "Mês final no formato AAAA-MM")
        private String ate;
        /** Unidade (com as de baixo) */
        private Long deptId;
        /** Uma impressora só (ficha do ativo) */
        private Long ativoId;
    }

    @Data
    public static class PaginasLinha {
        private Long ativoId;
        private String nome;
        private String fabricante;
        private String modelo;
        private String numeroSerie;
        private String unidade;
        private String ip;
        /** Contador na última leitura */
        private Long contador;
        private java.time.LocalDate ultimaLeitura;
        /** AAAA-MM → páginas no mês; sem valor = sem leitura no mês ou contador zerado */
        private java.util.Map<String, Long> meses;
        private Long total;
    }

    @Data
    public static class Paginas {
        private List<String> meses;
        private List<PaginasLinha> linhas;
    }

}
