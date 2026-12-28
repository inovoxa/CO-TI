package cn.iocoder.yudao.module.inventario.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * OID de um modelo de telefone para um campo (número ou série): aprendido pela varredura SNMP ou informado à mão.
 */
@TableName("cmdb.telefone_oid")
@KeySequence("cmdb.telefone_oid_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TelefoneOidDO extends BaseDO {

    @TableId
    private Long id;
    private String modelo;
    /** numero | serie */
    private String campo;
    private String oid;
    /** aprendido | manual */
    private String origem;
    /** OIDs que deram o valor certo em todos os aparelhos vistos (um por linha) */
    private String candidatos;
    private Integer confirmacoes;
    private Long aprendidoDe;
    private LocalDateTime aprendidoEm;

}
