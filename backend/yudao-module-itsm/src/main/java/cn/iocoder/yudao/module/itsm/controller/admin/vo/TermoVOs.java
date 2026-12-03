package cn.iocoder.yudao.module.itsm.controller.admin.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

public final class TermoVOs {

    private TermoVOs() {
    }

    @Data
    public static class Resp {
        private Long id;
        private Long movimentoId;
        private Long itemId;
        private String tipoItem;
        private String item;
        private String identificador;
        private Long userId;
        private String pessoa;
        private String login;
        /** pendente | assinado | cancelado */
        private String situacao;
        private String hash;
        private LocalDateTime criadoEm;
        private LocalDateTime assinadoEm;
        private String ip;
        private LocalDateTime encerradoEm;
        private String encerramento;
        private LocalDateTime avisadoEm;
        private String entreguePor;
        /** Só na consulta de um termo: o texto exato e, se assinado, o registro da assinatura */
        private String documento;
        private String carimbo;
        /** O documento guardado continua batendo com o hash */
        private Boolean integro;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class PaginaReq extends PageParam {
        /** Pessoa, item, identificador ou o código de verificação (hash, inteiro ou o começo) */
        @Size(max = 120)
        private String busca;
        private String situacao;
        private Long userId;
        /** Só os pendentes há mais destes dias */
        private Integer pendenteHaDias;
    }

    @Data
    public static class AssinarReq {
        @NotNull
        private Long id;
        /** O código mostrado na tela: garante que a pessoa assinou exatamente o texto que leu */
        @NotBlank
        @Size(max = 64)
        private String hash;
    }

    @Data
    public static class CancelarReq {
        @NotNull
        private Long id;
        @NotBlank(message = "Informe o motivo")
        @Size(max = 150)
        private String motivo;
    }

    @Data
    public static class TextoReq {
        @Size(max = 4000)
        private String texto;
    }

    @Data
    public static class Contagens {
        private long pendentes;
        /** Pendentes há mais de 7 dias */
        private long atrasados;
        private long assinados;
    }

}
