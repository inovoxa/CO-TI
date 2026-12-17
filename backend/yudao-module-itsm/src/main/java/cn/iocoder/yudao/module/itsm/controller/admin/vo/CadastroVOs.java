package cn.iocoder.yudao.module.itsm.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Cadastros do ITSM: categorias, equipes e origens.
 */
public final class CadastroVOs {

    private CadastroVOs() {
    }

    @Data
    public static class CategoriaSalvar {
        private Long id;
        @Schema(description = "0 = raiz")
        private Long parentId = 0L;
        @NotBlank(message = "Informe o nome")
        @Size(max = 100, message = "O nome pode ter no máximo 100 caracteres")
        private String nome;
        @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z0-9._-]*$", message = "O código só pode ter letras, números, ponto, hífen e sublinhado")
        private String codigo;
        @Size(max = 1000)
        private String descricao;
        private Long tecnicoId;
        private Long equipeId;
        @Schema(description = "SLA de atendimento da categoria; vazio = o da prioridade")
        private Long slaAtendimentoId;
        @Schema(description = "SLA de solução da categoria; vazio = o da prioridade")
        private Long slaSolucaoId;
        private Boolean visivelPortal = true;
        private Boolean paraIncidente = true;
        private Boolean paraRequisicao = true;
        private Boolean ativo = true;
        @Min(0) @Max(100000)
        private Integer ordem = 0;
    }

    @Data
    public static class EquipeSalvar {
        private Long id;
        @NotBlank(message = "Informe o nome")
        @Size(max = 100)
        private String nome;
        @Size(max = 500)
        private String descricao;
        @Email(message = "E-mail inválido")
        @Size(max = 128)
        private String email;
        @Size(max = 255)
        private String grupoAd;
        private Boolean ativo = true;
        @Schema(description = "Chamado que chega à equipe vai também para um técnico: nenhuma, rodizio ou menos_ocupado")
        @Pattern(regexp = "nenhuma|rodizio|menos_ocupado", message = "Distribuição inválida")
        private String distribuicao = "nenhuma";
        /** Membros da equipe (substitui a lista atual) */
        private List<Membro> membros = new ArrayList<>();
    }

    @Data
    public static class Membro {
        @NotNull
        private Long userId;
        private Boolean supervisor = false;
        private String nome;
    }

    @Data
    public static class EquipeResp {
        private Long id;
        private String nome;
        private String descricao;
        private String email;
        private String grupoAd;
        private Boolean ativo;
        private String distribuicao;
        private List<Membro> membros = new ArrayList<>();
    }

    @Data
    public static class OrigemSalvar {
        private Long id;
        @NotBlank(message = "Informe o nome")
        @Size(max = 100)
        private String nome;
        private Boolean padraoPortal = false;
        private Boolean padraoEmail = false;
        private Boolean ativo = true;
    }

    @Data
    public static class SistemaSalvar {
        private Long id;
        @NotBlank(message = "Informe o nome")
        @Size(max = 150, message = "O nome pode ter no máximo 150 caracteres")
        private String nome;
        @NotBlank(message = "Informe o escopo")
        @Pattern(regexp = "^(saude|educacao|geral)$", message = "Escopo inválido: use saude, educacao ou geral")
        private String escopo;
        private Boolean exigeDadosSaude = false;
        private Boolean ativo = true;
    }

    @Data
    public static class OcupacaoSalvar {
        private Long id;
        @Size(max = 10)
        @Pattern(regexp = "^[0-9A-Za-z-]*$", message = "O código só pode ter letras, números e hífen")
        private String codigo;
        @NotBlank(message = "Informe o nome")
        @Size(max = 200, message = "O nome pode ter no máximo 200 caracteres")
        private String nome;
        private Boolean exigeMicroarea = false;
        private Boolean ativo = true;
    }

    /** Sistema na lista do formulário (portal): só o que a pessoa precisa ver e o que as condições usam. */
    public record SistemaOpcao(String nome, String escopo, boolean dadosSaude) {
    }

    /** Ocupação na lista do formulário (portal). */
    public record OcupacaoOpcao(String nome, String codigo, boolean microarea) {
    }

    /** Aprovador na lista do formulário (portal): o e-mail é o que a pergunta guarda. */
    public record AprovadorOpcao(String nome, String email, String setor) {
    }

}
