package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Mapa de impacto: o que fica sem rede se um equipamento parar, e de quem ele depende. */
public class ImpactoVOs {

    @Data
    public static class Impacto {
        /** De quem o ativo depende, do mais perto ao mais longe (o switch dele, o de cima...) */
        private List<Acima> acima = new ArrayList<>();
        /** O que fica sem rede se ele parar */
        private List<Afetado> afetados = new ArrayList<>();
        /** Tipo do ativo → quantos afetados */
        private Map<String, Integer> porTipo = new LinkedHashMap<>();
        private List<Pessoa> pessoas = new ArrayList<>();
        private List<Unidade> unidades = new ArrayList<>();
        /** Monitores cujo alvo é o próprio ativo ou um afetado */
        private List<Sistema> sistemas = new ArrayList<>();
        /** Quem acompanha o próprio equipamento fora do CO-TI (monitor SNMP do Kuma pelo IP dele) */
        private List<Monitorado> monitoradoPor = new ArrayList<>();
        /** Nenhuma ligação calculada em toda a instalação: o SNMP ainda não leu nenhum switch */
        private Boolean semDados;
        /** A lista passou do limite e foi cortada */
        private Boolean cortado;
        /** Quando as ligações foram vistas pela última vez (a leitura mais recente do SNMP) */
        private LocalDateTime atualizadoEm;
    }

    @Data
    public static class Acima {
        private Long ativoId;
        private String nome;
        private String tipo;
        private String ip;
        /** Porta dele onde está o de baixo */
        private String porta;
        private Integer nivel;
    }

    @Data
    public static class Afetado {
        private Long ativoId;
        private String nome;
        private String tipo;
        private String ip;
        private String situacao;
        private String usuario;
        private Long usuarioId;
        private String unidade;
        /** Por onde chega: o equipamento logo acima e a porta */
        private Long paiId;
        private String paiNome;
        private String porta;
        /** 1 = ligado direto; 2 = atrás de outro equipamento... */
        private Integer nivel;
        private LocalDateTime vistoEm;
    }

    @Data
    public static class Pessoa {
        private Long usuarioId;
        private String nome;
        private Integer equipamentos;
    }

    @Data
    public static class Unidade {
        private String nome;
        private Integer equipamentos;
    }

    @Data
    public static class Monitorado {
        /** ex.: "Kuma prefeitura" */
        private String origem;
        private String nome;
        /** 0 fora, 1 no ar, 2 pendente, 3 manutenção */
        private Integer estado;
    }

    @Data
    public static class Sistema {
        private Long monitorId;
        private String nome;
        private String alvo;
        /** 0 fora, 1 no ar, 2 pendente, 3 manutenção */
        private Integer estado;
        /** O ativo onde o alvo está */
        private String ativoNome;
    }

}
