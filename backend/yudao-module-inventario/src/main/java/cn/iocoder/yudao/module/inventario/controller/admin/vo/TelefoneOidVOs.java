package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** OIDs do número, do nº de série, do modelo exato e do firmware por modelo de telefone. */
public final class TelefoneOidVOs {

    private TelefoneOidVOs() {
    }

    /** Um modelo de telefone (como o aparelho informa), com os OIDs que o CTI usa para ler cada campo. */
    @Data
    public static class Modelo {
        private String modelo;
        private String fabricante;
        /** Telefones deste modelo (fora os baixados) */
        private long telefones;
        /** Quantos já têm o ramal lido do aparelho */
        private long numeroDoAparelho;
        /** Quantos têm ramal digitado ou da planilha: é deles que o OID é aprendido */
        private long numeroConhecido;
        private Campo numero;
        private Campo serie;
        private Campo modeloExato;
        private Campo firmware;
        /** Modelos exatos já conhecidos dos aparelhos deste modelo ("9608G, J139") */
        private String exatos;
    }

    @Data
    public static class Campo {
        private Long id;
        private String oid;
        /** aprendido | manual */
        private String origem;
        /** Vezes que outro aparelho do modelo confirmou o OID */
        private int confirmacoes;
        /** OIDs que deram o valor certo (o primeiro é o usado) */
        private List<String> candidatos;
        private String aprendidoDe;
        private LocalDateTime aprendidoEm;
        /**
         * Quem gravou: no informado, quem salvou o OID (à mão ou pela planilha); no aprendido, quem digitou o valor no
         * aparelho de onde o CTI aprendeu
         */
        private String gravadoPor;
        private LocalDateTime gravadoEm;
    }

    @Data
    public static class SalvarReq {
        @NotBlank
        @Size(max = 255)
        private String modelo;
        @NotBlank
        @Pattern(regexp = "numero|serie|modelo|firmware")
        private String campo;
        /** Vazio = esquece o OID e volta a aprender */
        @Size(max = 200)
        private String oid;
    }

}
