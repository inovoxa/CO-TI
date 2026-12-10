package cn.iocoder.yudao.module.assistente.controller.admin.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** O que o assistente juntou sobre um chamado, para quem vai atender (só a equipe técnica vê). */
public final class AnaliseChamadoVOs {

    private AnaliseChamadoVOs() {
    }

    @Data
    public static class Analise {
        /** Artigos da base de conhecimento que batem com o chamado */
        private List<Artigo> artigos = new ArrayList<>();
        /** Chamados parecidos já resolvidos, com a solução usada */
        private List<Parecido> parecidos = new ArrayList<>();
        /** Quem abriu (lido do cadastro, não copiado) */
        private Solicitante solicitante;
        /** Equipamentos ligados ao chamado ou, se não há, os da pessoa no inventário */
        private List<Equipamento> equipamentos = new ArrayList<>();
        /** Monitores da unidade fora do ar agora, ou que caíram perto da abertura */
        private List<Monitor> monitoramento = new ArrayList<>();
        /** Problemas abertos com chamados da mesma unidade */
        private List<Problema> problemas = new ArrayList<>();
    }

    @Data
    public static class Artigo {
        private Long id;
        private String titulo;
        private String categoria;
    }

    @Data
    public static class Parecido {
        private Long id;
        private String titulo;
        private LocalDateTime solucionadoEm;
        /** Começo do texto da solução */
        private String solucao;
    }

    @Data
    public static class Solicitante {
        private Long id;
        private String nome;
        private String celular;
        private String email;
        private String unidade;
        /** Outros chamados da pessoa nos últimos 30 dias */
        private List<Recente> recentes = new ArrayList<>();
    }

    @Data
    public static class Recente {
        private Long id;
        private String titulo;
        private Integer status;
        private LocalDateTime abertoEm;
    }

    @Data
    public static class Equipamento {
        private Long id;
        private String nome;
        private String tipo;
        private String sistema;
        private String ip;
        private LocalDateTime ultimoContato;
        /** O que chama atenção: sem antivírus, disco cheio, sem contato, sistema sem suporte */
        private List<String> avisos = new ArrayList<>();
    }

    @Data
    public static class Monitor {
        private Long id;
        private String nome;
        private String estado;
        private LocalDateTime momento;
        /** Ainda está assim agora */
        private Boolean agora;
        private String mensagem;
    }

    @Data
    public static class Problema {
        private Long id;
        private String titulo;
        private Integer chamados;
        /** Este chamado já está ligado a ele */
        private Boolean ligado;
    }

}
