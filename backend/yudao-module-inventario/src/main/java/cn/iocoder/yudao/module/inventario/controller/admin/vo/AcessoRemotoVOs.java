package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

public class AcessoRemotoVOs {

    @Data
    @Schema(description = "Perfil de acesso remoto (as senhas ficam no cofre; aqui só o nome do segredo)")
    public static class Perfil {
        private Long id;
        private String nome;
        private String programa;
        private String programaRotulo;
        private Integer porta;
        private Long segredoId;
        private String segredoNome;
        private String roteadorEndereco;
        private Integer roteadorPorta;
        private Long roteadorSegredoId;
        private String roteadorSegredoNome;
        private String faixas;
        private Integer ordem;
        private Boolean ativo;
    }

    @Data
    public static class PerfilSalvar {
        private Long id;
        @NotBlank(message = "Informe o nome")
        @Size(max = 60)
        private String nome;
        @NotBlank(message = "Escolha o programa")
        private String programa;
        @Min(1) @Max(65535)
        private Integer porta;
        private Long segredoId;
        @Size(max = 100)
        private String roteadorEndereco;
        @Min(1) @Max(65535)
        private Integer roteadorPorta;
        private Long roteadorSegredoId;
        @Size(max = 2000)
        private String faixas;
        private Integer ordem;
        private Boolean ativo;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Schema(description = "Opção do botão Acesso remoto na ficha da máquina")
    public static class Opcao {
        private Long id;
        private String nome;
        private String programa;
        private String programaRotulo;
        /** Perfil sugerido para esta máquina (pela faixa de IP) */
        private boolean sugerido;
        /** Sem senha no cofre: o programa abre e pede a senha */
        private boolean semCredencial;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Pedido {
        private String ip;
        /** Uso único, vale 60 segundos: vai no endereço cti-acesso:// e o lançador troca pela conexão */
        private String ticket;
    }

    @Data
    public static class ResgateReq {
        @NotBlank
        @Size(max = 100)
        private String ticket;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Schema(description = "O que o lançador executa")
    public static class Conexao {
        /** Chave do programa: o lançador usa o executável que ele mesmo tem configurado para ela */
        private String programa;
        private List<String> argumentos;
        /** Só no RDP: a credencial vai pelo cmdkey e é apagada em seguida */
        private String rdpUsuario;
        private String rdpSenha;
        private String alvo;
        /** Nome da máquina, para o lançador mostrar */
        private String maquina;
    }

    @Data
    @AllArgsConstructor
    public static class ProgramaInfo {
        private String chave;
        private String rotulo;
        private int portaPadrao;
        private boolean pedeUsuario;
        private boolean aceitaSenha;
    }

}
