package cn.iocoder.yudao.module.itsm.dal.mysql;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoAtorDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface ChamadoAtorMapper extends BaseMapperX<ChamadoAtorDO> {

    /** Chamados abertos (antes de solucionado) em que cada pessoa é técnica: id → total */
    @Select("<script>SELECT a.user_id AS id, count(DISTINCT a.chamado_id) AS total FROM itsm.chamado_ator a"
            + " JOIN itsm.chamado c ON c.id = a.chamado_id"
            + " WHERE a.deleted = 0 AND c.deleted = 0 AND a.tipo = #{tipo} AND c.status &lt; #{solucionado}"
            + " AND a.user_id IN <foreach collection='ids' item='i' open='(' separator=',' close=')'>#{i}</foreach>"
            + " GROUP BY a.user_id</script>")
    List<Map<String, Object>> abertosPorTecnico(@Param("ids") Collection<Long> ids, @Param("tipo") int tipo,
                                                @Param("solucionado") int solucionado);

}
