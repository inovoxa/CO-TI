package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SegurancaVOs {

    private SegurancaVOs() {
    }

    @Data
    public static class Maquina {
        private Long ativoId;
        private String nome;
        private String unidade;
        private Long deptId;
        private String usuario;
        private int nota;
        /** boa | atencao | critica */
        private String faixa;
        /** Rótulos dos riscos */
        private List<String> riscos = new ArrayList<>();
        /** Os programas por trás dos riscos de software */
        private List<String> softwares = new ArrayList<>();
    }

    @Data
    public static class Unidade {
        private String unidade;
        private int computadores;
        private int media;
        private int criticas;
        private int atencao;
        /** Risco → quantos computadores */
        private Map<String, Integer> riscos = new LinkedHashMap<>();
    }

    /** Para a pessoa no portal ("Meu computador") */
    @Data
    public static class MeuComputador {
        private Long id;
        private String nome;
        private String tipo;
        private String patrimonio;
        private String fabricante;
        private String modelo;
        private String numeroSerie;
        private String sistema;
        private String processador;
        private Integer memoriaMb;
        private Long discoTotalMb;
        private Long discoLivreMb;
        private String discoTipo;
        private String ip;
        private String unidade;
        private LocalDateTime ultimoContato;
        private int chamadosAbertos;
        /** Avisos em linguagem simples: nivel (info | atencao | perigo) e texto */
        private List<Map<String, String>> avisos = new ArrayList<>();
    }

    @Data
    public static class Resultado {
        private int computadores;
        private int media;
        private int boas;
        private int atencao;
        private int criticas;
        /** Risco → quantos computadores */
        private Map<String, Integer> riscos = new LinkedHashMap<>();
        private List<Unidade> unidades = new ArrayList<>();
        /** Do pior para o melhor (até 500) */
        private List<Maquina> maquinas = new ArrayList<>();
        private boolean cortado;
    }

}
