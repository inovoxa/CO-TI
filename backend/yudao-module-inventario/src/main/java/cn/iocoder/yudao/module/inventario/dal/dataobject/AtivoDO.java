package cn.iocoder.yudao.module.inventario.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Ativo do CMDB: computador, notebook, servidor, impressora... (um registro por equipamento).
 */
@TableName("cmdb.ativo")
@KeySequence("cmdb.ativo_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AtivoDO extends BaseDO {

    @TableId
    private Long id;
    private String tipo;
    private String nome;
    private String situacao;
    private String patrimonio;
    private String numeroSerie;
    private String fabricante;
    private String modelo;
    private String uuid;
    private String soNome;
    private String soVersao;
    private String soArquitetura;
    private Boolean soSemSuporte;
    private String cpu;
    private Integer cpuNucleos;
    private Integer memoriaMb;
    private Long discoTotalMb;
    private Long discoLivreMb;
    /** ssd | hdd | misto | desconhecido; null sem discos informados */
    private String discoTipo;
    private String ip;
    /** Todos os IPs da máquina, o principal primeiro, separados por vírgula */
    private String ips;
    private String mac;
    private String dominio;
    private String usuarioLogin;
    private Long usuarioId;
    private Long deptId;
    private Boolean deptManual;
    private String antivirus;
    private String origem;
    private String deviceId;
    private String agente;
    private LocalDateTime primeiroInventario;
    private LocalDateTime ultimoInventario;
    private LocalDateTime ultimoContato;
    private String observacao;
    /** Contador de páginas (impressoras, pelo SNMP) */
    private Long paginas;
    /** sysLocation do SNMP */
    private String localizacao;
    /** Versão do firmware (SNMP, ou digitada num telefone para o CTI aprender o OID) */
    private String firmware;
    /** Modelo como o aparelho informa por SNMP: a chave dos OIDs por modelo de telefone (o campo modelo pode ser o exato) */
    private String modeloAparelho;
    /** sysDescr do SNMP: o que o aparelho diz que é */
    private String descricaoSnmp;
    /** TAG do agente (OCS /TAG=, GLPI Agent tag) */
    private String tag;
    /** Ramal do telefone (preenchido pela equipe ou pela planilha) */
    private String ramal;
    /** De onde veio o ramal: snmp (lido do aparelho pelo OID do modelo) | manual (digitado ou da planilha) */
    private String ramalOrigem;
    /** Gateway que o aparelho informa por SNMP (rota padrão) */
    private String gateway;
    /** Juntado em outro ativo pela limpeza (o registro fica removido) */
    private Long mescladoEm;

}
