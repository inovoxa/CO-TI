package cn.iocoder.yudao.module.itsm.dal.mysql;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.itsm.dal.dataobject.TermoDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TermoMapper extends BaseMapperX<TermoDO> {

    /** Trava a linha até o fim da transação: dois cliques em "Assinar" não gravam duas vezes. */
    @Select("SELECT * FROM itsm.termo WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    TermoDO selectByIdParaAtualizar(@Param("id") Long id);

}
