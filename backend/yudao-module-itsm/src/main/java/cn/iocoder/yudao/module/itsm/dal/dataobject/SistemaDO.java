package cn.iocoder.yudao.module.itsm.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * Sistema que se pode pedir nos formulários do catálogo (pergunta do tipo "sistema"), separado por escopo.
 */
@TableName("itsm.sistema")
@KeySequence("itsm.sistema_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SistemaDO extends BaseDO {

    public static final String SAUDE = "saude", EDUCACAO = "educacao", GERAL = "geral";

    @TableId
    private Long id;
    private String nome;
    /** saude, educacao ou geral */
    private String escopo;
    /** O formulário pede os dados da Saúde (CNS, conselho, endereço) quando este sistema é escolhido */
    private Boolean exigeDadosSaude;
    private Boolean ativo;

}
