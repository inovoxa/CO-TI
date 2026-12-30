package cn.iocoder.yudao.module.identidade.ad;

import cn.iocoder.yudao.module.system.service.auth.AutenticadorExterno.Motivo;
import lombok.Getter;

/**
 * O AD recusou o bind por um motivo que não é senha errada (conta bloqueada, senha vencida...). O motivo vem no
 * diagnóstico do erro 49 ("... data 775, ...").
 */
@Getter
public class AdContaRecusadaException extends RuntimeException {

    private final Motivo motivo;

    public AdContaRecusadaException(Motivo motivo) {
        super("O AD recusou a conta: " + motivo);
        this.motivo = motivo;
    }

}
