package cn.iocoder.yudao.module.system.service.auth;

import jakarta.annotation.Resource;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.AUTH_LOGIN_MUITAS_TENTATIVAS;

/**
 * CTI: senhas erradas seguidas para o mesmo usuário. Cada tentativa errada vai até o AD; sem este limite, alguém
 * chutando senha no CTI bloquearia a conta da rede de um colega. Passado o limite, o login daquele usuário fica
 * suspenso por alguns minutos sem consultar o AD. O contador zera quando a pessoa acerta ou quando o tempo passa.
 */
@Component
public class LimiteTentativasLogin {

    static final String CHAVE = "coti:login:falhas:";

    @Resource
    private StringRedisTemplate redis;
    @Autowired(required = false)
    private EventosSeguranca eventos;

    /** Abaixo do limite de bloqueio do AD, para o CTI segurar antes */
    @Value("${coti.seguranca.login.tentativas:4}")
    private int limite;
    @Getter
    @Value("${coti.seguranca.login.suspensao-minutos:5}")
    private int minutos;

    /** Recusa logo, sem ir ao AD, quem já passou do limite. */
    public void verificar(String username) {
        String n = redis.opsForValue().get(chave(username));
        if (n != null && Integer.parseInt(n) >= limite) {
            Long segundos = redis.getExpire(chave(username));
            long min = segundos == null || segundos <= 0 ? minutos : (segundos + 59) / 60;
            throw exception(AUTH_LOGIN_MUITAS_TENTATIVAS, minutos(min));
        }
    }

    /** Conta uma senha errada e devolve quantas ainda pode errar (0 = suspenso agora). */
    public int errou(String username) {
        String chave = chave(username);
        Long n = redis.opsForValue().increment(chave);
        long feitas = n == null ? 1 : n;
        if (feitas == 1) {
            redis.expire(chave, Duration.ofMinutes(minutos));
        }
        int restam = (int) Math.max(0, limite - feitas);
        if (restam == 0) {
            // o prazo recomeça a contar a partir da suspensão
            redis.expire(chave, Duration.ofMinutes(minutos));
            if (eventos != null) {
                try {
                    eventos.registrar("login.suspenso", null, username, Map.of("tentativas", feitas, "minutos", minutos));
                } catch (RuntimeException ignorada) {
                    // a trilha nunca derruba o login
                }
            }
        }
        return restam;
    }

    public void acertou(String username) {
        redis.delete(chave(username));
    }

    /** "1 minuto", "5 minutos" */
    public static String minutos(long n) {
        return n == 1 ? "1 minuto" : n + " minutos";
    }

    static String chave(String username) {
        return CHAVE + (username == null ? "" : username.strip().toLowerCase(Locale.ROOT));
    }

}
