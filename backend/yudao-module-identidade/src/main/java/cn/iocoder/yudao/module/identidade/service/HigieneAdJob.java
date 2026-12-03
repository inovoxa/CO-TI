package cn.iocoder.yudao.module.identidade.service;

import cn.iocoder.yudao.framework.redis.core.ExecucaoUnica;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Todo dia de manhã: varre o AD (só leitura) para a higiene e avisa no sino o que é grave. Com o AD desligado, nada. */
@Slf4j
@Component
public class HigieneAdJob {

    @Resource
    private HigieneAdService higieneAdService;
    @Resource
    private AdConfiguracaoService configuracao;
    @Resource
    private ExecucaoUnica execucaoUnica;

    @Scheduled(cron = "${coti.ad.cron-higiene:0 20 6 * * *}")
    public void executar() {
        if (!configuracao.atual().isHabilitado()) {
            return;
        }
        execucaoUnica.executar("identidade:higiene-ad", Duration.ofHours(2), () -> {
            try {
                higieneAdService.varrer(null);
                higieneAdService.avisar();
            } catch (Exception e) {
                log.error("[executar][falha na varredura da higiene do AD]", e);
            }
        });
    }

}
