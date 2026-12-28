package cn.iocoder.yudao.module.inventario.controller.admin.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class AtivoVOs {

    private AtivoVOs() {
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class PaginaReq extends PageParam {
        /** Nome, patrimônio, série, IP, MAC, ramal, usuário */
        private String busca;
        /** desktop, notebook...; "computador" = desktop ou notebook */
        private String tipo;
        /** em_uso, estoque...; "nao_baixado" = todos menos os baixados */
        private String situacao;
        private Long deptId;
        private Long usuarioId;
        /** sem_suporte | antivirus | sem_contato | sem_ramal | sem_sinal (não visto na rede nem pelo SNMP) */
        private String alerta;
        private Long softwareId;
        /** Nome do sistema operacional (igual) */
        private String sistema;
        private String fabricante;
        private String modelo;
        /** ativo | desatualizado | ausente | desconhecido */
        private String antivirus;
        /** ssd | hdd | misto | desconhecido; "com_ssd" = ssd ou misto */
        private String discoTipo;
        /** ocs | glpi_agent | manual */
        private String origem;
        /** Memória em GB (inclusive) */
        private Integer memoriaMinGb;
        private Integer memoriaMaxGb;
        private String tag;
        /** Tela Ativos: os telefones têm tela própria e ficam fora (só sem filtro de tipo; o PDF por unidade não manda) */
        /** Tela Ativos: sem telefones e impressoras, que têm tela própria */
        private Boolean semTelefones;
        /**
         * Coluna clicada no cabeçalho: nome, tag, sistema, usuario, unidade, ip, contato, situacao, antivirus, memoria, disco,
         * tipo, patrimonio, ramal, mac, fabricante, modelo, serie, visto
         */
        private String ordem;
        /** asc | desc */
        private String direcao;
    }

    /** Valores existentes para os filtros, com quantos ativos têm cada um. */
    @Data
    public static class Opcoes {
        private List<Map<String, Object>> sistemas;
        private List<Map<String, Object>> fabricantes;
        private List<Map<String, Object>> modelos;
        private List<Map<String, Object>> tags;
    }

    @Data
    public static class Resp {
        private Long id;
        private String tipo;
        private String nome;
        private String situacao;
        private String tag;
        private String patrimonio;
        private String numeroSerie;
        private String fabricante;
        private String modelo;
        private String soNome;
        private String soVersao;
        private String soArquitetura;
        private Boolean soSemSuporte;
        private String cpu;
        private Integer cpuNucleos;
        private Integer memoriaMb;
        private Long discoTotalMb;
        private Long discoLivreMb;
        private String discoTipo;
        private String ip;
        /** Todos os IPs, o principal primeiro (a unidade vem do primeiro que cai numa faixa) */
        private String ips;
        private String mac;
        private String dominio;
        private String usuarioLogin;
        private Long usuarioId;
        private String usuarioNome;
        private Long deptId;
        private String deptNome;
        private Boolean deptManual;
        private String antivirus;
        private String origem;
        private String agente;
        private LocalDateTime primeiroInventario;
        private LocalDateTime ultimoInventario;
        private LocalDateTime ultimoContato;
        /** Sem contato há mais dias que o configurado */
        private Boolean semContato;
        private String observacao;
        /** Contador de páginas (impressora pelo SNMP) */
        private Long paginas;
        private String localizacao;
        private String firmware;
        private String descricaoSnmp;
        private String ramal;
        /** snmp = lido do aparelho; manual ou vazio = digitado ou da planilha */
        private String ramalOrigem;
        /** Gateway de rede: o que o aparelho informa; senão o das máquinas com agente na mesma sub-rede */
        private String gateway;
        /** aparelho | sub-rede (de onde veio o gateway) */
        private String gatewayOrigem;
        // só na lista de telefones
        /** Última vez que a descoberta de rede viu o MAC */
        private LocalDateTime vistoNaRede;
        /** Switch e porta em que o MAC aparece (SNMP dos switches) */
        private String switchNome;
        private String switchPorta;
        /** Sem sinal (nem descoberta de rede nem SNMP) há mais dias que o configurado */
        private Boolean semSinal;
        /** Quem é o ramal na lista "Ramais e telefones" (nome e setor) */
        private String ramalNome;
        // só na lista de impressoras
        /** Toner, cilindro e kits, com o nível em % quando a impressora informa */
        private List<Suprimento> suprimentos;
        /** Menor nível (%) entre os suprimentos */
        private Integer menorSuprimento;
        /** Páginas impressas desde o começo do mês (contador de agora menos a última leitura do mês passado) */
        private Long paginasMes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Suprimento {
        private String descricao;
        private Integer percentual;
    }

    @Data
    public static class Componente {
        private Long id;
        private String tipo;
        private String descricao;
        private Map<String, Object> dados;
    }

    @Data
    public static class SoftwareInstalado {
        private Long id;
        private Long softwareId;
        private String nome;
        private String editora;
        private String versao;
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDate instaladoEm;
        private String arquitetura;
    }

    @Data
    public static class ChamadoVinculado {
        private Long id;
        private Long chamadoId;
        private String titulo;
        private Integer status;
        private LocalDateTime abertoEm;
    }

    @Data
    public static class Detalhe {
        private Resp ativo;
        private List<Componente> componentes = new ArrayList<>();
        private List<SoftwareInstalado> softwares = new ArrayList<>();
        private List<ChamadoVinculado> chamados = new ArrayList<>();
        private List<AlertaVOs.Resp> alertas = new ArrayList<>();
        /** Peças do estoque da GTI instaladas nesta máquina (ou que saíram dela) */
        private List<PecaEstoque> estoque = new ArrayList<>();
    }

    @Data
    public static class PecaEstoque {
        private LocalDateTime quando;
        /** retirada (instalada nesta máquina) | devolucao (saiu dela) */
        private String movimento;
        private Integer quantidade;
        private String item;
        private String tipoItem;
        private String identificador;
        private String pessoa;
        private Long chamadoId;
    }

    /** Ligação na rede pelo SNMP dos switches: em que porta o ativo está e, se for switch, o que está em cada porta. */
    @Data
    public static class Conexao {
        private Porta conectadoEm;
        private List<Item> portas = new ArrayList<>();

        @Data
        public static class Porta {
            private Long switchId;
            private String switchNome;
            private String switchIp;
            private String porta;
            private Integer vlan;
            /** Quantos MACs a porta tem: muitos = porta de subida (outro switch no meio) */
            private Integer macsNaPorta;
            private Boolean subida;
            private LocalDateTime vistoEm;
        }

        @Data
        public static class Item {
            private String porta;
            /** mac | lldp */
            private String tipo;
            private String mac;
            private Integer vlan;
            private Long ativoId;
            private String ativoNome;
            private String ativoTipo;
            private String vizinho;
            private String vizinhoPorta;
            private Integer macsNaPorta;
        }
    }

    @Data
    public static class Historico {
        private Long id;
        private LocalDateTime quando;
        private String tipo;
        private String campo;
        private String antes;
        private String depois;
        private String usuario;
    }

    /** Ativo cadastrado à mão (impressora, telefone, equipamento sem agente). */
    @Data
    public static class CriarReq {
        @NotBlank
        @Size(max = 255)
        private String nome;
        @NotBlank
        private String tipo;
        @Size(max = 100)
        private String patrimonio;
        @Size(max = 100)
        private String numeroSerie;
        @Size(max = 255)
        private String fabricante;
        @Size(max = 255)
        private String modelo;
        @Size(max = 64)
        private String ip;
        /** Aceita 00:1B:4F:12:34:56, 00-1b-4f-12-34-56 ou 001B4F123456 */
        @Size(max = 32)
        private String mac;
        @Size(max = 20)
        private String ramal;
        private Long deptId;
        private Long usuarioId;
        private String observacao;
    }

    /** O que a equipe pode mudar. Campos nulos ficam como estão; o que vem do agente só muda em ativo manual. */
    @Data
    public static class AtualizarReq {
        @NotNull
        private Long id;
        private String situacao;
        @Size(max = 100)
        private String patrimonio;
        /** Unidade escolhida à mão (deixa de seguir a do usuário). Use {@link #deptAutomatico} para voltar. */
        private Long deptId;
        private Boolean deptAutomatico;
        private Long usuarioId;
        private String observacao;
        /** Vazio apaga */
        @Size(max = 20)
        private String ramal;
        // só para ativo manual
        @Size(max = 255)
        private String nome;
        private String tipo;
        @Size(max = 100)
        private String numeroSerie;
        @Size(max = 255)
        private String fabricante;
        @Size(max = 255)
        private String modelo;
        @Size(max = 64)
        private String ip;
        @Size(max = 32)
        private String mac;
        /**
         * Só telefone. Série, modelo e firmware de telefone podem ser digitados mesmo vindo do SNMP: é deles que o CTI
         * aprende o OID de cada modelo
         */
        @Size(max = 100)
        private String firmware;
    }

    @Data
    public static class VinculoReq {
        @NotNull
        private Long chamadoId;
        @NotNull
        private Long ativoId;
    }

    @Data
    public static class SoftwareResp {
        private Long id;
        private String nome;
        private String editora;
        private Long instalacoes;
        private Long versoes;
        /** Licenças do ITSM em que o software conta */
        private List<String> licencas;
    }

    /** Painel da página "Agentes": como apontar os agentes e quem está reportando. */
    @Data
    public static class PainelAgentes {
        private String endereco;
        private List<String> redes;
        private boolean comSenha;
        private int prologoHoras;
        private int inventarioDias;
        private int semContatoDias;
        private Map<String, Long> porOrigem;
        private List<Map<String, Object>> versoes;
        private long semContato;
        private long ultimas24h;
        private List<Resp> recentes;
    }

}
