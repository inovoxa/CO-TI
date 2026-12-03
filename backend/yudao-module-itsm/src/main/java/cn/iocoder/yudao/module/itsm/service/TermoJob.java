package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.redis.core.ExecucaoUnica;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Todo dia de manhã: lembra quem ainda não assinou o termo de responsabilidade (no máximo a cada 3 dias por termo). */
@Slf4j
@Component
public class TermoJob {

    @Resource
    private TermoService termoService;
    @Resource
    private ExecucaoUnica execucaoUnica;

    @Scheduled(cron = "${coti.itsm.cron-lembrete-termo:0 40 8 * * MON-FRI}")
    public void lembrar() {
        execucaoUnica.executar("itsm:lembrete-termo", Duration.ofMinutes(30), () -> {
            try {
                int n = termoService.lembrar();
                if (n > 0) {
                    log.info("[lembrar][{} termo(s) pendente(s) lembrado(s)]", n);
                }
            } catch (Exception e) {
                log.error("[lembrar][falha no lembrete dos termos]", e);
            }
        });
    }

}
