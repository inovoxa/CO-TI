package cn.iocoder.yudao.module.system.dal.mysql.notify;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyCategoriaDesligadaDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface NotifyCategoriaDesligadaMapper extends BaseMapperX<NotifyCategoriaDesligadaDO> {

    default List<NotifyCategoriaDesligadaDO> selectListByUserId(Long userId) {
        return selectList(NotifyCategoriaDesligadaDO::getUserId, userId);
    }

}
