package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.HistoricoAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbHistoricoMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.ACESSO_REMOTO_INVALIDO;

/**
 * Acesso remoto a partir do inventário: o botão da ficha copia o IP da máquina para o técnico colar no programa de acesso
 * remoto (o Aspia não abre por link). O CO-TI não conecta nada sozinho: registra quem pediu acesso a qual máquina.
 */
@Service
public class AcessoRemotoService {

    /** IPv4, IPv6 ou nome de máquina */
    private static final Pattern ENDERECO = Pattern.compile("^[0-9a-zA-Z.:\\-\\[\\]]{1,100}$");

    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbHistoricoMapper cmdbHistoricoMapper;
    @Resource
    private AuditoriaService auditoria;

    /** O IP da máquina; o pedido fica na auditoria e no histórico do ativo. O escopo de unidade vale (mapper). */
    public String registrar(Long ativoId, Long userId) {
        AtivoDO a = cmdbAtivoMapper.selectById(ativoId);
        if (a == null) {
            throw exception(ACESSO_REMOTO_INVALIDO, "máquina não encontrada");
        }
        String ip = a.getIp() == null ? "" : a.getIp().trim();
        if (!ENDERECO.matcher(ip).matches()) {
            throw exception(ACESSO_REMOTO_INVALIDO, "a máquina não tem IP no inventário");
        }
        auditoria.registrar("inventario.acesso_remoto", userId, null, Map.of("ativo", a.getNome(), "ip", ip));
        cmdbHistoricoMapper.insert(HistoricoAtivoDO.builder().ativoId(a.getId()).quando(LocalDateTime.now()).tipo("manual")
                .campo("acesso_remoto").depois("IP copiado para acesso remoto (" + ip + ")").userId(userId).build());
        return ip;
    }

}
