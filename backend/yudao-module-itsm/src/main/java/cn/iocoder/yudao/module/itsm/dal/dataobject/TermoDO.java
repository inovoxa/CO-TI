package cn.iocoder.yudao.module.itsm.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/** Termo de responsabilidade digital de um item retirado do estoque. Não se apaga. */
@TableName("itsm.termo")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true, exclude = "documento")
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TermoDO extends BaseDO {

    /** Dado pelo TermoService antes de gravar (o número vai escrito no documento); @KeySequence o trocaria por outro valor */
    @TableId(type = IdType.INPUT)
    private Long id;
    private Long movimentoId;
    private Long itemId;
    /** Quem assina */
    private Long userId;
    private String pessoa;
    /** Texto exato apresentado e assinado */
    private String documento;
    /** SHA-256 do documento */
    private String hash;
    /** pendente | assinado | cancelado */
    private String situacao;
    private LocalDateTime assinadoEm;
    private String ip;
    private String navegador;
    private LocalDateTime encerradoEm;
    private String encerramento;
    private LocalDateTime avisadoEm;
    private Long entreguePor;

}
