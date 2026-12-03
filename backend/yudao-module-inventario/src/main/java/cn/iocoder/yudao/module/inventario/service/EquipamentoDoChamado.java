package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.ChamadoAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.HistoricoAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbChamadoAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbHistoricoMapper;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoAtorDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoAtorMapper;
import cn.iocoder.yudao.module.itsm.enums.AtorTipo;
import cn.iocoder.yudao.module.itsm.service.ChamadoEvento;
import cn.iocoder.yudao.module.itsm.service.ChamadoService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Chamado aberto já com a máquina: se quem pediu tem um único computador (desktop ou notebook) em uso no inventário,
 * ele é ligado ao chamado na criação, e o técnico abre o chamado vendo hardware, alertas e histórico. Com mais de uma
 * máquina (ou nenhuma), não liga nada: escolher a errada atrapalharia mais que ajudar. O técnico desliga se não for ela.
 */
@Slf4j
@Service
public class EquipamentoDoChamado {

    static final Set<String> COMPUTADORES = Set.of("desktop", "notebook");

    @Resource
    private ChamadoAtorMapper chamadoAtorMapper;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbChamadoAtivoMapper cmdbChamadoAtivoMapper;
    @Resource
    private CmdbHistoricoMapper cmdbHistoricoMapper;
    @Resource
    private ChamadoService chamadoService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public void aoCriarChamado(ChamadoEvento e) {
        if (!"criado".equals(e.acao())) {
            return;
        }
        try {
            ligar(e.chamadoId());
        } catch (Exception ex) {
            // ligar a máquina é ajuda, não pode atrapalhar a abertura do chamado
            log.warn("[aoCriarChamado][chamado {}: {}]", e.chamadoId(), ex.getMessage());
        }
    }

    void ligar(Long chamadoId) {
        if (cmdbChamadoAtivoMapper.selectCount(new LambdaQueryWrapperX<ChamadoAtivoDO>().eq(ChamadoAtivoDO::getChamadoId, chamadoId)) > 0) {
            return;   // já tem máquina (ligada na abertura por outro caminho)
        }
        List<Long> solicitantes = chamadoAtorMapper.selectList(new LambdaQueryWrapperX<ChamadoAtorDO>()
                        .eq(ChamadoAtorDO::getChamadoId, chamadoId).eq(ChamadoAtorDO::getTipo, AtorTipo.SOLICITANTE.getCodigo()))
                .stream().map(ChamadoAtorDO::getUserId).filter(Objects::nonNull).distinct().toList();
        if (solicitantes.isEmpty()) {
            return;
        }
        List<AtivoDO> maquinas = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().in(AtivoDO::getUsuarioId, solicitantes)
                .in(AtivoDO::getTipo, COMPUTADORES).eq(AtivoDO::getSituacao, "em_uso").isNull(AtivoDO::getMescladoEm));
        AtivoDO a = unica(maquinas);
        if (a == null) {
            return;
        }
        cmdbChamadoAtivoMapper.insert(ChamadoAtivoDO.builder().chamadoId(chamadoId).ativoId(a.getId()).criadoEm(LocalDateTime.now()).build());
        chamadoService.registrarSistema(chamadoId, null, "ativo", null, a.getNome() + " (o computador em uso de quem pediu)");
        cmdbHistoricoMapper.insert(HistoricoAtivoDO.builder().ativoId(a.getId()).quando(LocalDateTime.now()).tipo("manual").campo("chamado")
                .depois("Ligado ao chamado #" + chamadoId + " na abertura (único computador em uso de quem pediu)").build());
    }

    /** A máquina, se for uma só; mais de uma (ou nenhuma) não decide nada. */
    static AtivoDO unica(List<AtivoDO> maquinas) {
        return maquinas.size() == 1 ? maquinas.get(0) : null;
    }

}
