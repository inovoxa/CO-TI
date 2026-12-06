package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Mudança com itens afetados: os equipamentos em que ela mexe e o que fica sem rede por causa deles. */
public class MudancaImpactoVOs {

    @Data
    public static class Equipamento {
        private Long ativoId;
        private String nome;
        private String tipo;
        private String ip;
        private String unidade;
        /** Quem incluiu e quando */
        private String incluidoPor;
        private LocalDateTime incluidoEm;
    }

    @Data
    public static class Resumo {
        private Long mudancaId;
        /** Os escolhidos na mudança */
        private List<Equipamento> equipamentos = new ArrayList<>();
        /** O que fica sem rede por causa deles (sem repetir os escolhidos) */
        private List<ImpactoVOs.Afetado> afetados = new ArrayList<>();
        private Map<String, Integer> porTipo = new LinkedHashMap<>();
        private List<ImpactoVOs.Pessoa> pessoas = new ArrayList<>();
        private List<ImpactoVOs.Unidade> unidades = new ArrayList<>();
        /** Monitores dos escolhidos e dos afetados: ficam em manutenção durante a janela */
        private List<ImpactoVOs.Sistema> sistemas = new ArrayList<>();
        private Boolean cortado;
        private Boolean semDados;
        private LocalDateTime atualizadoEm;
        /** Janela prevista da mudança */
        private LocalDateTime inicioPrevisto;
        private LocalDateTime fimPrevisto;
        /** A janela está valendo agora (mudança aberta e dentro do horário): os monitores estão em manutenção */
        private Boolean emJanela;
        /** Por que os monitores não vão entrar em manutenção (sem janela, mudança encerrada...); null = vão entrar */
        private String semManutencao;
        /** O usuário pode incluir e tirar equipamentos */
        private Boolean podeEditar;
    }

    @Data
    public static class IncluirReq {
        @NotNull
        private Long mudancaId;
        @NotNull
        private Long ativoId;
    }

}
