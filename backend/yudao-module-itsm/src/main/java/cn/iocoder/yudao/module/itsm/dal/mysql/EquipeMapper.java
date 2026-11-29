package cn.iocoder.yudao.module.itsm.dal.mysql;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface EquipeMapper extends BaseMapperX<EquipeDO> {

    /** Trava a equipe até o fim da transação: dois chamados ao mesmo tempo não caem no mesmo técnico do rodízio */
    @Select("SELECT * FROM itsm.equipe WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    EquipeDO travar(@Param("id") Long id);

    @Update("UPDATE itsm.equipe SET ultimo_distribuido_id = #{userId} WHERE id = #{id}")
    void marcarDistribuido(@Param("id") Long id, @Param("userId") Long userId);

}
