package cn.iocoder.yudao.module.chat.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/** Reação rápida de uma pessoa a uma mensagem (uma por emoji). Tirar a reação apaga a linha. */
@TableName("chat.reacao")
@KeySequence("chat.reacao_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatReacaoDO extends BaseDO {

    @TableId
    private Long id;
    private Long mensagemId;
    private Long userId;
    private String emoji;

}
