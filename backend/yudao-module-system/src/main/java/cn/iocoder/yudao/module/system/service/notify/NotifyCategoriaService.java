package cn.iocoder.yudao.module.system.service.notify;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.categoria.NotifyCategoriaRespVO;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyCategoriaDesligadaDO;
import cn.iocoder.yudao.module.system.dal.mysql.notify.NotifyCategoriaDesligadaMapper;
import cn.iocoder.yudao.module.system.dal.mysql.notify.NotifyMessageMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Categorias do sino que cada pessoa desligou. Desligada, a categoria não gera aviso no sino (os outros canais, como
 * e-mail e WhatsApp, seguem as próprias regras) e o que estava sem ler dela é marcado como lido.
 */
@Service
public class NotifyCategoriaService {

    @Resource
    private NotifyCategoriaDesligadaMapper desligadaMapper;
    @Resource
    private NotifyMessageMapper notifyMessageMapper;

    /** Uma instalação, um servidor: cache simples, trocado a cada alteração (o monitor manda muitos avisos) */
    private final Map<Long, Set<String>> cache = new ConcurrentHashMap<>();

    public Set<String> desligadas(Long userId) {
        return cache.computeIfAbsent(userId, id -> desligadaMapper.selectListByUserId(id).stream()
                .map(NotifyCategoriaDesligadaDO::getCategoria).collect(Collectors.toUnmodifiableSet()));
    }

    /** O sino dessa pessoa recebe avisos desse modelo? */
    public boolean recebe(Long userId, Integer userType, String templateCode) {
        return !UserTypeEnum.ADMIN.getValue().equals(userType) || !desligadas(userId).contains(NotifyCategorias.de(templateCode));
    }

    @Transactional(rollbackFor = Exception.class)
    public void alterar(Long userId, String categoria, boolean ativa) {
        if (NotifyCategorias.porId(categoria) == null) {
            throw ServiceExceptionUtil.exception(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.NOTIFY_CATEGORIA_NAO_EXISTE);
        }
        List<NotifyCategoriaDesligadaDO> atuais = desligadaMapper.selectListByUserId(userId).stream()
                .filter(d -> categoria.equals(d.getCategoria())).toList();
        if (ativa) {
            atuais.forEach(d -> desligadaMapper.deleteById(d.getId()));
        } else if (atuais.isEmpty()) {
            desligadaMapper.insert(NotifyCategoriaDesligadaDO.builder().userId(userId).categoria(categoria).build());
            notifyMessageMapper.updateCategoriaRead(userId, UserTypeEnum.ADMIN.getValue(), categoria);
        }
        cache.remove(userId);
    }

    /** As categorias, na ordem do sino, com o que está sem ler em cada uma */
    public List<NotifyCategoriaRespVO> resumo(Long userId) {
        Set<String> desligadas = desligadas(userId);
        Map<String, Long> naoLidas = notifyMessageMapper.selectUnreadCountByTemplate(userId, UserTypeEnum.ADMIN.getValue())
                .entrySet().stream().collect(Collectors.groupingBy(e -> NotifyCategorias.de(e.getKey()),
                        Collectors.summingLong(Map.Entry::getValue)));
        return NotifyCategorias.TODAS.stream().map(c -> new NotifyCategoriaRespVO(c.id(), c.nome(), c.icone(),
                !desligadas.contains(c.id()), naoLidas.getOrDefault(c.id(), 0L))).toList();
    }

}
