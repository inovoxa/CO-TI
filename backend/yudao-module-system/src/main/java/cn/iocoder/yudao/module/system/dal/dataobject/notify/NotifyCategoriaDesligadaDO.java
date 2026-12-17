package cn.iocoder.yudao.module.system.dal.dataobject.notify;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/** Categoria de notificação que a pessoa desligou no sino: o sino deixa de receber avisos dela. */
@TableName("system_notify_categoria_desligada")
@KeySequence("system_notify_categoria_desligada_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotifyCategoriaDesligadaDO extends BaseDO {

    @TableId
    private Long id;
    private Long userId;
    /** Id em {@link cn.iocoder.yudao.module.system.service.notify.NotifyCategorias} */
    private String categoria;

}
