package cn.iocoder.yudao.module.itsm.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * Ocupação (CBO) que se escolhe nas perguntas do tipo "ocupacao" dos formulários; a resposta guarda o nome.
 */
@TableName("itsm.ocupacao")
@KeySequence("itsm.ocupacao_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OcupacaoDO extends BaseDO {

    @TableId
    private Long id;
    /** Código da CBO (opcional) */
    private String codigo;
    private String nome;
    /** Agente comunitário e afins: o formulário pede a microárea */
    private Boolean exigeMicroarea;
    private Boolean ativo;

}
