package cn.iocoder.yudao.module.itsm.controller.admin.vo;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** Problema em massa na unidade. */
public final class SurtoVOs {

    private SurtoVOs() {
    }

    @Data
    public static class Grupo {
        /** Departamento da unidade (Unidades e endereços) */
        private Long unidadeId;
        private String unidade;
        private List<Item> chamados;
        /** Quantos ainda não estão em nenhum problema */
        private Integer soltos;
        /** Problema aberto em que parte do grupo já está: sugerido para juntar os outros */
        private Long problemaId;
        private String problema;
    }

    @Data
    public static class Item {
        private Long id;
        private String titulo;
        private LocalDateTime abertoEm;
        private Integer status;
        private Long problemaId;
    }

    @Data
    public static class AgruparReq {
        @NotEmpty(message = "Escolha os chamados")
        private List<Long> chamadoIds;
        /** Vazio: cria um problema a partir do primeiro chamado */
        private Long problemaId;
    }

    @Data
    public static class ProblemaDaUnidade {
        private Long id;
        private String titulo;
        /** Desde quando: o primeiro chamado da unidade nele */
        private LocalDateTime desde;
        /** Quantos chamados da unidade já estão nele */
        private Integer pessoas;
        /** O chamado da própria pessoa nesse problema, se já tem */
        private Long meuChamadoId;
    }

    @Data
    public static class JuntarReq {
        @NotNull(message = "Informe o problema")
        private Long problemaId;
    }

}
