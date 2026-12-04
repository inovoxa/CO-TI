package cn.iocoder.yudao.module.inventario.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/** Regra de software desatualizado ou sem suporte (ver {@code dominio.SoftwareDesatualizado}). */
@TableName("cmdb.software_regra")
@KeySequence("cmdb.software_regra_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SoftwareRegraDO extends BaseDO {

    @TableId
    private Long id;
    private String nome;
    /** Palavras que precisam aparecer no nome do software */
    private String padrao;
    /** Palavras que descartam o software */
    private String excluir;
    /** minima | recente | sem_suporte */
    private String tipo;
    private String versaoMinima;
    /** recente: quantas versões principais atrás ainda valem */
    private Integer tolerancia;
    private String motivo;
    private Boolean ativo;
    /** Pacote do OCS que remove o software ("Remover nas N máquinas") */
    private Long pacoteRemocaoId;

}
