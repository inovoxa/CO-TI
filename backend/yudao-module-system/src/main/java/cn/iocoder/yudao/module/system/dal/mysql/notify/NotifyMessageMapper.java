package cn.iocoder.yudao.module.system.dal.mysql.notify;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessageMyPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessagePageReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyMessageDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import cn.iocoder.yudao.module.system.service.notify.NotifyCategorias;

@Mapper
public interface NotifyMessageMapper extends BaseMapperX<NotifyMessageDO> {

    default PageResult<NotifyMessageDO> selectPage(NotifyMessagePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<NotifyMessageDO>()
                .eqIfPresent(NotifyMessageDO::getUserId, reqVO.getUserId())
                .eqIfPresent(NotifyMessageDO::getUserType, reqVO.getUserType())
                .likeIfPresent(NotifyMessageDO::getTemplateCode, reqVO.getTemplateCode())
                .eqIfPresent(NotifyMessageDO::getTemplateType, reqVO.getTemplateType())
                .betweenIfPresent(NotifyMessageDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(NotifyMessageDO::getId));
    }

    default PageResult<NotifyMessageDO> selectPage(NotifyMessageMyPageReqVO reqVO, Long userId, Integer userType) {
        return selectPage(reqVO, new LambdaQueryWrapperX<NotifyMessageDO>()
                .eqIfPresent(NotifyMessageDO::getReadStatus, reqVO.getReadStatus())
                .betweenIfPresent(NotifyMessageDO::getCreateTime, reqVO.getCreateTime())
                .eq(NotifyMessageDO::getUserId, userId)
                .eq(NotifyMessageDO::getUserType, userType)
                .orderByDesc(NotifyMessageDO::getId));
    }

    default int updateListRead(Collection<Long> ids, Long userId, Integer userType) {
        return update(new NotifyMessageDO().setReadStatus(true).setReadTime(LocalDateTime.now()),
                new LambdaQueryWrapperX<NotifyMessageDO>()
                        .in(NotifyMessageDO::getId, ids)
                        .eq(NotifyMessageDO::getUserId, userId)
                        .eq(NotifyMessageDO::getUserType, userType)
                        .eq(NotifyMessageDO::getReadStatus, false));
    }

    default int updateListRead(Long userId, Integer userType) {
        return update(new NotifyMessageDO().setReadStatus(true).setReadTime(LocalDateTime.now()),
                new LambdaQueryWrapperX<NotifyMessageDO>()
                        .eq(NotifyMessageDO::getUserId, userId)
                        .eq(NotifyMessageDO::getUserType, userType)
                        .eq(NotifyMessageDO::getReadStatus, false));
    }

    /** Só os da categoria do sino (pelo prefixo do modelo); "outros" = os que não casam com nenhuma */
    static void daCategoria(QueryWrapperX<NotifyMessageDO> w, String categoria) {
        if (categoria == null || categoria.isBlank()) {
            return;
        }
        if (NotifyCategorias.OUTROS.equals(categoria)) {
            NotifyCategorias.prefixosConhecidos().forEach(p -> w.notLikeRight("template_code", p));
            return;
        }
        NotifyCategorias.Categoria c = NotifyCategorias.porId(categoria);
        List<String> prefixos = c == null ? List.of("~nenhuma~") : c.prefixos();
        w.and(q -> {
            for (int i = 0; i < prefixos.size(); i++) {
                (i == 0 ? q : q.or()).likeRight("template_code", prefixos.get(i));
            }
        });
    }

    default List<NotifyMessageDO> selectUnreadList(Long userId, Integer userType, String categoria, Integer size) {
        QueryWrapperX<NotifyMessageDO> w = new QueryWrapperX<>();
        w.eq("user_id", userId).eq("user_type", userType).eq("read_status", false);
        daCategoria(w, categoria);
        w.orderByDesc("id").limitN(size);
        return selectList(w);
    }

    default int updateCategoriaRead(Long userId, Integer userType, String categoria) {
        QueryWrapperX<NotifyMessageDO> w = new QueryWrapperX<>();
        w.eq("user_id", userId).eq("user_type", userType).eq("read_status", false);
        daCategoria(w, categoria);
        return update(new NotifyMessageDO().setReadStatus(true).setReadTime(LocalDateTime.now()), w);
    }

    /** Não lidas por modelo (o serviço agrupa por categoria) */
    default Map<String, Long> selectUnreadCountByTemplate(Long userId, Integer userType) {
        QueryWrapperX<NotifyMessageDO> w = new QueryWrapperX<>();
        w.select("template_code", "count(*) AS total").eq("user_id", userId).eq("user_type", userType)
                .eq("read_status", false).groupBy("template_code");
        Map<String, Long> m = new LinkedHashMap<>();
        for (Map<String, Object> linha : selectMaps(w)) {
            Object total = linha.get("total");
            m.put(String.valueOf(linha.get("template_code")), total instanceof Number n ? n.longValue() : 0L);
        }
        return m;
    }

    default List<NotifyMessageDO> selectUnreadListByUserIdAndUserType(Long userId, Integer userType, Integer size) {
        return selectList(new QueryWrapperX<NotifyMessageDO>() // 由于要使用 limitN 语句，所以只能用 QueryWrapperX
                .eq("user_id", userId)
                .eq("user_type", userType)
                .eq("read_status", false)
                .orderByDesc("id").limitN(size));
    }

    default Long selectUnreadCountByUserIdAndUserType(Long userId, Integer userType) {
        return selectCount(new LambdaQueryWrapperX<NotifyMessageDO>()
                .eq(NotifyMessageDO::getReadStatus, false)
                .eq(NotifyMessageDO::getUserId, userId)
                .eq(NotifyMessageDO::getUserType, userType));
    }

}
