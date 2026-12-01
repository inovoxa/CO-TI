package cn.iocoder.yudao.module.inventario.dal.mysql;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Contador de páginas por impressora e dia (cmdb.leitura_paginas). Sem BaseDO: é só série histórica.
 */
@Mapper
public interface CmdbLeituraPaginasMapper {

    record Leitura(Long ativoId, LocalDate dia, Long paginas) {
    }

    /** Grava a leitura do dia; outra no mesmo dia substitui (vale a última). */
    @Insert("INSERT INTO cmdb.leitura_paginas (ativo_id, dia, paginas, lido_em) VALUES (#{ativoId}, #{dia}, #{paginas}, now()) "
            + "ON CONFLICT (ativo_id, dia) DO UPDATE SET paginas = EXCLUDED.paginas, lido_em = now()")
    void gravar(@Param("ativoId") Long ativoId, @Param("dia") LocalDate dia, @Param("paginas") Long paginas);

    /** Leituras destes ativos até {@code ate}, em ordem de ativo e dia. */
    @Select("<script>SELECT ativo_id, dia, paginas FROM cmdb.leitura_paginas WHERE dia &lt;= #{ate} AND ativo_id IN "
            + "<foreach collection='ids' item='i' open='(' separator=',' close=')'>#{i}</foreach> ORDER BY ativo_id, dia</script>")
    List<Leitura> listar(@Param("ids") Collection<Long> ids, @Param("ate") LocalDate ate);

}
