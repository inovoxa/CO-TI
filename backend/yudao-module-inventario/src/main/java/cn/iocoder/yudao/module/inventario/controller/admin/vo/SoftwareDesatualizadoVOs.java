package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

public final class SoftwareDesatualizadoVOs {

    private SoftwareDesatualizadoVOs() {
    }

    @Data
    public static class Regra {
        private Long id;
        @Size(max = 100)
        private String nome;
        @Size(max = 200)
        private String padrao;
        @Size(max = 200)
        private String excluir;
        /** minima | recente | sem_suporte */
        private String tipo;
        @Size(max = 50)
        private String versaoMinima;
        private Integer tolerancia;
        @Size(max = 300)
        private String motivo;
        private Boolean ativo;
        /** Pacote do OCS que remove o software */
        private Long pacoteRemocaoId;
        // só na resposta
        private String pacoteRemocao;
        /** Versão mínima ou a mais recente vista no parque */
        private String referencia;
        /** Computadores (que quem consulta enxerga) com o software */
        private int instalacoes;
        private int problemas;
        /** Alguns nomes do catálogo que a regra pegou, para conferir o padrão */
        private List<String> softwares = new ArrayList<>();
    }

    @Data
    public static class Item {
        private Long ativoId;
        private String ativo;
        private String unidade;
        private String usuario;
        private Long regraId;
        private String regra;
        /** Nomes do catálogo que caíram na regra neste computador */
        private String software;
        private String versao;
        /** desatualizado | sem_suporte | suspeito */
        private String situacao;
        private String referencia;
        private String motivo;
        private Long deptId;
        /** Problema aceito por uma exceção vigente: o texto dela (nulo = não aceito) */
        private String aceite;
    }

    /** Exceção com prazo numa regra */
    @Data
    public static class Excecao {
        private Long id;
        @jakarta.validation.constraints.NotNull(message = "Escolha a regra")
        private Long regraId;
        /** Um computador ou... */
        private Long ativoId;
        /** ...uma unidade inteira (com os subsetores) */
        private Long deptId;
        @jakarta.validation.constraints.NotBlank(message = "Informe o motivo")
        @Size(max = 300)
        private String motivo;
        @jakarta.validation.constraints.NotBlank(message = "Informe o responsável")
        @Size(max = 150)
        private String responsavel;
        @jakarta.validation.constraints.NotNull(message = "Informe até quando vale")
        private java.time.LocalDate validoAte;
        // só na resposta
        private String regra;
        private String ativo;
        private String unidade;
        private boolean vigente;
        private java.time.LocalDateTime criadoEm;
    }

    /** Software que apareceu pela primeira vez em computadores no período */
    @Data
    public static class Recente {
        private Long softwareId;
        private String software;
        private String editora;
        private int maquinas;
        private java.time.LocalDateTime primeiraVez;
        private java.time.LocalDateTime ultimaVez;
        private List<String> exemplos = new ArrayList<>();
        /** A regra que já pega o software, se houver */
        private String regra;
        private String regraTipo;
    }

    @Data
    public static class Resultado {
        private int computadores;
        /** Computadores com algum problema */
        private int computadoresComProblema;
        private int problemas;
        /** Problemas aceitos por exceção vigente (não entram em problemas) */
        private int aceitos;
        private List<Regra> regras = new ArrayList<>();
        private List<Item> itens = new ArrayList<>();
        /** A lista foi cortada (o total está em problemas) */
        private boolean cortado;
    }

}
