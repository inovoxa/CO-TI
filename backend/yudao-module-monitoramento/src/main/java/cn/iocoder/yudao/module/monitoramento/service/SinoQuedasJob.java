package cn.iocoder.yudao.module.monitoramento.service;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.redis.core.ExecucaoUnica;
import cn.iocoder.yudao.module.monitoramento.dal.dataobject.MonitorDO;
import cn.iocoder.yudao.module.monitoramento.dal.mysql.MonMonitorMapper;
import cn.iocoder.yudao.module.monitoramento.dominio.Estados;
import cn.iocoder.yudao.module.system.dal.dataobject.monitor.MonitorUnitDO;
import cn.iocoder.yudao.module.system.dal.mysql.monitor.MonitorUnitMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Avisa no sino as quedas confirmadas. Uma piscada na rede (o monitor cai e volta em um ou dois minutos) não vira
 * notificação: só a queda que continua fora depois de {@code coti.monitoramento.sino-apos-minutos} (5 por padrão). As
 * quedas confirmadas na mesma rodada vão num aviso só por pessoa. Os canais de aviso (e-mail, Telegram...) seguem as
 * regras de cada monitor, sem mudança.
 */
@Slf4j
@Component
public class SinoQuedasJob {

    @Resource
    private MonMonitorMapper monMonitorMapper;
    @Resource
    private MonitorUnitMapper monitorUnitMapper;
    @Resource
    private SinoMonitorService sinoMonitorService;
    @Resource
    private ExecucaoUnica execucaoUnica;

    @Value("${coti.monitoramento.sino-apos-minutos:5}")
    private int aposMinutos;

    @Scheduled(fixedDelayString = "${coti.monitoramento.sino-verificar-ms:60000}", initialDelay = 90_000)
    public void verificar() {
        execucaoUnica.executar("monitoramento:sino-quedas", Duration.ofMinutes(2), this::verificarAgora);
    }

    void verificarAgora() {
        LocalDateTime limite = LocalDateTime.now().minusMinutes(Math.max(0, aposMinutos));
        List<MonitorDO> fora = monMonitorMapper.selectList(new LambdaQueryWrapperX<MonitorDO>()
                .eq(MonitorDO::getAtivo, true)
                .eq(MonitorDO::getEstado, Estados.FORA)
                .le(MonitorDO::getEstadoDesde, limite)
                .apply("(sino_avisado_desde IS NULL OR sino_avisado_desde <> estado_desde)"));
        if (fora.isEmpty()) {
            return;
        }
        // marca antes de avisar: se o aviso falhar, a queda não vira enxurrada na próxima rodada
        List<Long> ids = fora.stream().map(MonitorDO::getId).toList();
        monMonitorMapper.update(null, new LambdaUpdateWrapper<MonitorDO>().in(MonitorDO::getId, ids)
                .eq(MonitorDO::getEstado, Estados.FORA).setSql("sino_avisado_desde = estado_desde"));
        Set<Long> unidades = fora.stream().map(MonitorDO::getUnidadeId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nomes = unidades.isEmpty() ? Map.of() : monitorUnitMapper.selectByIds(unidades).stream()
                .collect(Collectors.toMap(MonitorUnitDO::getId, MonitorUnitDO::getName, (a, b) -> a));
        List<SinoMonitorService.Queda> quedas = fora.stream()
                .map(m -> new SinoMonitorService.Queda(m, m.getUnidadeId() == null ? null : nomes.get(m.getUnidadeId()))).toList();
        log.info("[monitoramento] sino: {} queda(s) confirmada(s) depois de {} min", quedas.size(), aposMinutos);
        sinoMonitorService.cairam(quedas);
    }

}
