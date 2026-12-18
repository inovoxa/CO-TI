package cn.iocoder.yudao.module.inventario.dal.dataobject;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * Forma de acessar uma máquina (ex.: "VNC Prefeitura", "Aspia", "RustDesk"): o programa, a porta e as credenciais, que
 * ficam no cofre de senhas (aqui só o id do segredo). As faixas de IP sugerem o perfil certo na ficha da máquina.
 */
@TableName("cmdb.acesso_remoto_perfil")
@KeySequence("cmdb.acesso_remoto_perfil_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AcessoRemotoPerfilDO extends BaseDO {

    @TableId
    private Long id;
    private String nome;
    /** Chave de {@link cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto.Programa} */
    private String programa;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer porta;
    /** Segredo do cofre com usuário e senha */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long segredoId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String roteadorEndereco;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer roteadorPorta;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long roteadorSegredoId;
    /** Faixas de IP (CIDR), uma por linha, em que este perfil é o sugerido */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String faixas;
    private Integer ordem;
    private Boolean ativo;

}
