package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeMembroDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoAtorMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMembroMapper;
import cn.iocoder.yudao.module.itsm.dominio.Distribuicao;
import cn.iocoder.yudao.module.itsm.enums.AtorTipo;
import cn.iocoder.yudao.module.itsm.enums.ChamadoStatus;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Distribuição automática dentro da equipe: quando um chamado chega a uma equipe que distribui (rodízio ou menos
 * ocupado), um técnico dela também é atribuído. A equipe continua no chamado, para os outros membros enxergarem.
 *
 * <p>Recebe quem é membro, está ativo no sistema e tem a permissão de atender. O supervisor só recebe se a equipe não tiver
 * outro membro que atenda.
 */
@Service
public class DistribuicaoService {

    @Resource
    private EquipeMapper equipeMapper;
    @Resource
    private EquipeMembroMapper equipeMembroMapper;
    @Resource
    private ChamadoAtorMapper atorMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;

    /** Quem recebeu e por quê, para a linha do tempo do chamado */
    public record Escolha(Long userId, String nome, String equipe, String modo) {

        public String descricao() {
            return nome + " (equipe " + equipe + ", " + Distribuicao.rotulo(modo) + ")";
        }
    }

    /**
     * Escolhe o técnico e já marca a vez dele no rodízio. Chamar dentro da transação que grava o chamado: a equipe fica
     * travada até o fim dela.
     *
     * @return nulo quando a equipe não distribui ou não tem ninguém que possa receber
     */
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public Escolha escolher(Long equipeId) {
        EquipeDO e = equipeId == null ? null : equipeMapper.travar(equipeId);
        if (e == null || !Boolean.TRUE.equals(e.getAtivo()) || e.getDistribuicao() == null
                || Distribuicao.NENHUMA.equals(e.getDistribuicao())) {
            return null;
        }
        List<EquipeMembroDO> membros = equipeMembroMapper.selectList(EquipeMembroDO::getEquipeId, equipeId);
        Map<Long, AdminUserRespDTO> usuarios = adminUserApi.getUserMap(membros.stream().map(EquipeMembroDO::getUserId).toList());
        List<EquipeMembroDO> aptos = membros.stream().filter(m -> {
            AdminUserRespDTO u = usuarios.get(m.getUserId());
            return u != null && Objects.equals(u.getStatus(), CommonStatusEnum.ENABLE.getStatus())
                    && permissionApi.hasAnyPermissions(m.getUserId(), ChamadoService.P_ATENDER);
        }).toList();
        List<Long> candidatos = aptos.stream().filter(m -> !Boolean.TRUE.equals(m.getSupervisor())).map(EquipeMembroDO::getUserId).toList();
        if (candidatos.isEmpty()) {
            candidatos = aptos.stream().map(EquipeMembroDO::getUserId).toList();
        }
        if (candidatos.isEmpty()) {
            return null;
        }
        Map<Long, Long> abertos = new HashMap<>();
        if (Distribuicao.MENOS_OCUPADO.equals(e.getDistribuicao())) {
            for (Map<String, Object> l : atorMapper.abertosPorTecnico(candidatos, AtorTipo.TECNICO.getCodigo(),
                    ChamadoStatus.SOLUCIONADO.getCodigo())) {
                abertos.put(((Number) l.get("id")).longValue(), ((Number) l.get("total")).longValue());
            }
        }
        Long escolhido = Distribuicao.escolher(e.getDistribuicao(), candidatos, e.getUltimoDistribuidoId(), abertos);
        if (escolhido == null) {
            return null;
        }
        equipeMapper.marcarDistribuido(equipeId, escolhido);
        return new Escolha(escolhido, usuarios.get(escolhido).getNickname(), e.getNome(), e.getDistribuicao());
    }

}
