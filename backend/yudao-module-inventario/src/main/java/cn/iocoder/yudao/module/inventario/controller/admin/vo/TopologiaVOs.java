package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Topologia de uma unidade: a árvore de equipamentos pelas portas dos switches, com o estado dos monitores. */
public class TopologiaVOs {

    @Data
    public static class Topologia {
        private Long deptId;
        private String unidade;
        /** O link principal da unidade (Monitoramento → Unidades), quando há */
        private Estado link;
        private List<No> nos = new ArrayList<>();
        private List<Desconhecido> desconhecidos = new ArrayList<>();
        /** Nenhuma ligação calculada em toda a instalação */
        private Boolean semDados;
        /** Leitura mais recente das portas entre os equipamentos da árvore */
        private LocalDateTime atualizadoEm;
        /** Posições arrumadas à mão no desenho; quem não está aqui entra na arrumação automática */
        private List<Posicao> posicoes = new ArrayList<>();
        /** Por que o mapa está vazio (só quando semDados) */
        private Diagnostico diagnostico;
    }

    /** Onde a corrente Kuma/descoberta → SNMP → portas → ligações parou */
    @Data
    public static class Diagnostico {
        /** Credenciais SNMP ativas cadastradas; 0 = a varredura usa a comunidade public padrão */
        private Integer credenciais;
        private Integer servidoresKuma;
        /** Switches (monitores SNMP) que o Kuma informou na última leitura */
        private Integer switchesDoKuma;
        /** IPs tentados pelo SNMP e quantos responderam */
        private Integer tentados;
        private Integer responderam;
        /** Equipamentos com a tabela de MACs/LLDP lida */
        private Integer comPortas;
        private LocalDateTime ultimaVarredura;
        /** Intervalo da varredura automática, em horas (0 = só manual) */
        private Double intervaloHoras;
        /** Os últimos erros das tentativas (IP: erro), para o técnico conferir */
        private List<String> erros = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Posicao {
        /** link | a:<id do ativo> | g:<id do switch>:<tipo> | d:<id do switch>:<MAC> */
        @NotBlank
        @Size(max = 160)
        private String chave;
        @NotNull
        private Double x;
        @NotNull
        private Double y;
    }

    @Data
    public static class SalvarPosicoes {
        @NotNull
        private Long deptId;
        @NotNull
        @Size(max = 5000)
        @Valid
        private List<Posicao> posicoes;
    }

    @Data
    public static class No {
        private Long id;
        private String nome;
        private String tipo;
        private String ip;
        private String usuario;
        /** Quem está acima (null = topo da árvore) e em que porta dele */
        private Long paiId;
        private String porta;
        /** Equipamento de outra unidade que está no caminho (o switch central do prédio, por exemplo) */
        private Boolean foraDaUnidade;
        /** Estado pelo monitor do CO-TI ou do Kuma ligado a ele; null = sem monitor */
        private Estado estado;
        private LocalDateTime vistoEm;
    }

    @Data
    public static class Estado {
        /** 0 fora, 1 no ar, 2 pendente, 3 manutenção; null = ainda não verificado */
        private Integer estado;
        /** De onde veio: "Monitor e-SUS" ou "Kuma prefeitura · SW-CORE" */
        private String origem;
    }

    @Data
    public static class Desconhecido {
        private Long switchId;
        private String switchNome;
        private String porta;
        private String mac;
        /** O que a descoberta de rede sabe dele (IP e nome), quando viu o MAC */
        private String ip;
        private String nome;
        private String fabricante;
        /** MAC aleatório: celular ou notebook no Wi-Fi, máquina virtual */
        private Boolean aleatorio;
        private LocalDateTime vistoEm;
    }

}
