package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.redis.core.ExecucaoUnica;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;

/** Dia 1 de cada mês, de manhã: o relatório do mês anterior de cada unidade (se o modelo de e-mail estiver ligado). */
@Slf4j
@Component
public class RelatorioMensalJob {

    @Resource
    private RelatorioMensalUnidadeService relatorioMensalUnidadeService;
    @Resource
    private ExecucaoUnica execucaoUnica;

    @Scheduled(cron = "${coti.inventario.relatorio-mensal-cron:0 0 7 1 * *}")
    public void enviar() {
        // uma vez por mês, mesmo com mais de uma instância do backend
        execucaoUnica.executar("inventario:relatorio-mensal:" + YearMonth.now(), Duration.ofDays(20), () -> {
            try {
                relatorioMensalUnidadeService.enviarMesAnterior(LocalDate.now());
            } catch (RuntimeException e) {
                log.error("[enviar][falha no relatório mensal das unidades]", e);
            }
        });
    }

}
