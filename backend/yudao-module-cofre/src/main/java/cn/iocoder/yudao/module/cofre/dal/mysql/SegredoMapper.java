package cn.iocoder.yudao.module.cofre.dal.mysql;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.cofre.dal.dataobject.SegredoDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface SegredoMapper extends BaseMapperX<SegredoDO> {

    @Select("SELECT nextval('cofre.segredo_seq')")
    Long proximoId();

    /**
     * Quantas pessoas que hoje não podem mais ver a senha (saíram da pasta ou foram desativadas) a viram depois da
     * última troca. Lido da trilha de auditoria a cada consulta: trocar a senha zera, sem marcação guardada à parte.
     */
    @Select("<script>"
            + "SELECT s.id AS segredo, count(DISTINCT a.user_id) AS pessoas"
            + " FROM cofre.segredo s"
            + " JOIN identidade.auditoria a ON a.acao IN ('cofre.senha_vista', 'cofre.senha_usada')"
            + "  AND (a.detalhes::jsonb ->> 'segredo')::bigint = s.id AND a.momento &gt; s.senha_alterada_em"
            + " LEFT JOIN system_users u ON u.id = a.user_id"
            + " WHERE s.deleted = 0 AND s.id IN <foreach collection='ids' item='i' open='(' separator=',' close=')'>#{i}</foreach>"
            + "  AND (u.id IS NULL OR u.deleted &lt;&gt; 0 OR u.status &lt;&gt; 0 OR NOT EXISTS ("
            + "   SELECT 1 FROM cofre.pasta_membro m WHERE m.pasta_id = s.pasta_id AND m.user_id = a.user_id AND m.deleted = 0))"
            + " GROUP BY s.id"
            + "</script>")
    List<Map<String, Object>> trocasPendentes(@Param("ids") Collection<Long> ids);

    /** O que aconteceu com uma senha (vista, criada, alterada), do mais recente para o mais antigo. */
    @Select("SELECT a.momento, a.acao, a.user_id AS \"userId\", a.ip"
            + " FROM identidade.auditoria a"
            + " WHERE a.acao IN ('cofre.senha_vista', 'cofre.senha_usada', 'cofre.senha_criada', 'cofre.senha_alterada')"
            + "  AND (a.detalhes::jsonb ->> 'segredo')::bigint = #{id}"
            + " ORDER BY a.momento DESC LIMIT 200")
    List<Map<String, Object>> historico(@Param("id") Long id);

}
