package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.redis.core.ExecucaoUnica;
import cn.iocoder.yudao.module.inventario.config.InventarioProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Varredura SNMP no intervalo configurado ({@code coti.inventario.snmp-intervalo-ms}), em uma instância só.
 */
@Component
@Slf4j
public class SnmpJob {

    @Resource
    private InventarioProperties inventarioProperties;
    @Resource
    private SnmpService snmpService;
    @Resource
    private ExecucaoUnica execucaoUnica;
    @Resource
    private ImpactoService impactoService;

    /** Na primeira passada depois de subir, calcula o mapa de impacto se as portas já existem e ele não */
    private boolean impactoConferido;

    private long ultima = System.currentTimeMillis();

    @Scheduled(fixedDelay = 60_000, initialDelay = 180_000)
    public void executar() {
        if (!impactoConferido) {
            impactoConferido = true;
            try {
                if (impactoService.semLigacoesComPortas()) {
                    impactoService.recalcular();
                }
            } catch (RuntimeException e) {
                log.warn("[impacto] cálculo inicial não rodou: {}", e.getMessage());
            }
        }
        long intervalo = inventarioProperties.getSnmpIntervaloMs();
        if (intervalo <= 0 || System.currentTimeMillis() - ultima < intervalo) {
            return;
        }
        if (execucaoUnica.executar("inventario:snmp", Duration.ofMillis(intervalo).minusSeconds(5), this::varrer)) {
            ultima = System.currentTimeMillis();
        }
    }

    private void varrer() {
        try {
            snmpService.varrer();
        } catch (ServiceException e) {
            log.info("[snmp] varredura agendada não rodou: {}", e.getMessage());
        } catch (RuntimeException e) {
            log.error("[snmp] falha na varredura agendada", e);
        }
    }

}
