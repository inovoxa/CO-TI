package cn.iocoder.yudao.module.inventario.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDate;

/** Exceção com prazo numa regra de software: para um computador ou para uma unidade (com os subsetores). */
@TableName("cmdb.software_excecao")
@KeySequence("cmdb.software_excecao_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SoftwareExcecaoDO extends BaseDO {

    @TableId
    private Long id;
    private Long regraId;
    private Long ativoId;
    private Long deptId;
    private String motivo;
    private String responsavel;
    private LocalDate validoAte;

}
