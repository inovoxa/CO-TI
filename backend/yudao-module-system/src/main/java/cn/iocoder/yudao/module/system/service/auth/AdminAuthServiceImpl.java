package cn.iocoder.yudao.module.system.service.auth;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.system.api.logger.dto.LoginLogCreateReqDTO;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.social.dto.SocialUserBindReqDTO;
import cn.iocoder.yudao.module.system.api.social.dto.SocialUserRespDTO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.*;
import cn.iocoder.yudao.module.system.convert.auth.AuthConvert;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.enums.logger.LoginLogTypeEnum;
import cn.iocoder.yudao.module.system.enums.logger.LoginResultEnum;
import cn.iocoder.yudao.module.system.enums.oauth2.OAuth2ClientConstants;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import cn.iocoder.yudao.module.system.service.logger.LoginLogService;
import cn.iocoder.yudao.module.system.service.member.MemberService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import cn.iocoder.yudao.module.system.service.social.SocialUserService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.anji.captcha.model.common.ResponseModel;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;

/**
 * Auth Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AdminAuthServiceImpl implements AdminAuthService {

    @Resource
    private AdminUserService userService;
    @Autowired(required = false)
    private AutenticadorExterno autenticadorExterno;
    @Autowired(required = false)
    private SegundoFator segundoFator;
    @Autowired(required = false)
    private EventosSeguranca eventosSeguranca;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Autowired(required = false)
    private LimiteTentativasLogin limiteTentativas;
    /** CTI: auto-cadastro, SMS e login social ficam desligados; o acesso é por usuário e senha (AD ou local) */
    @Value("${coti.seguranca.login-alternativo:false}")
    private boolean loginAlternativo;

    private static final String CHAVE_DESAFIO_MFA = "coti:mfa:desafio:";
    private static final Duration VALIDADE_DESAFIO_MFA = Duration.ofMinutes(5);
    private static final int TENTATIVAS_MFA = 5;
    @Resource
    private LoginLogService loginLogService;
    @Resource
    private OAuth2TokenService oauth2TokenService;
    @Resource
    private SocialUserService socialUserService;
    @Resource
    private MemberService memberService;
    @Resource
    private Validator validator;
    @Resource
    private CaptchaService captchaService;
    @Resource
    private SmsCodeApi smsCodeApi;

    /**
     * 验证码的开关，默认为 true
     */
    @Value("${yudao.captcha.enable:true}")
    @Setter // 为了单测：开启或者关闭验证码
    private Boolean captchaEnable;

    @Override
    public AdminUserDO authenticate(String username, String password) {
        final LoginLogTypeEnum logTypeEnum = LoginLogTypeEnum.LOGIN_USERNAME;
        // CTI: depois de várias senhas erradas seguidas o acesso fica suspenso aqui, antes de o AD bloquear a conta da rede
        if (limiteTentativas != null) {
            limiteTentativas.verificar(username);
        }
        // CTI: diretório externo (AD) primeiro; se ele não decidir, segue a senha local
        if (autenticadorExterno != null) {
            AutenticadorExterno.Resultado externo = autenticadorExterno.autenticar(username, password);
            if (externo.getTipo() == AutenticadorExterno.Tipo.ACEITO) {
                validateUserStatus(externo.getUsuario(), username, logTypeEnum);
                acertou(username);
                return externo.getUsuario();
            }
            if (externo.getTipo() == AutenticadorExterno.Tipo.RECUSADO) {
                createLoginLog(externo.getUsuario() != null ? externo.getUsuario().getId() : null,
                        username, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
                throw recusa(username, externo.getMotivo());
            }
        }
        // 校验账号是否存在
        AdminUserDO user = userService.getUserByUsername(username);
        if (user == null) {
            createLoginLog(null, username, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
            throw recusa(username, AutenticadorExterno.Motivo.SENHA);
        }
        if (!userService.isPasswordMatch(password, user.getPassword())) {
            createLoginLog(user.getId(), username, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
            throw recusa(username, AutenticadorExterno.Motivo.SENHA);
        }
        // 校验是否禁用
        validateUserStatus(user, username, logTypeEnum);
        acertou(username);
        return user;
    }

    private void acertou(String username) {
        if (limiteTentativas != null) {
            limiteTentativas.acertou(username);
        }
    }

    /** CTI: a mensagem diz o motivo; só a senha errada conta para a suspensão (as outras vêm com a senha certa). */
    private RuntimeException recusa(String username, AutenticadorExterno.Motivo motivo) {
        return switch (motivo == null ? AutenticadorExterno.Motivo.SENHA : motivo) {
            case SENHA -> {
                int restam = limiteTentativas == null ? Integer.MAX_VALUE : limiteTentativas.errou(username);
                if (restam <= 0) {
                    yield exception(AUTH_LOGIN_MUITAS_TENTATIVAS, LimiteTentativasLogin.minutos(limiteTentativas.getMinutos()));
                }
                yield restam <= 2 ? exception(AUTH_LOGIN_RESTAM_TENTATIVAS,
                        restam == 1 ? "Mais 1 tentativa errada" : "Mais " + restam + " tentativas erradas",
                        LimiteTentativasLogin.minutos(limiteTentativas.getMinutos()))
                        : exception(AUTH_LOGIN_BAD_CREDENTIALS);
            }
            case BLOQUEADA -> exception(AUTH_LOGIN_AD_BLOQUEADA);
            case SENHA_VENCIDA -> exception(AUTH_LOGIN_AD_SENHA_VENCIDA);
            case TROCAR_SENHA -> exception(AUTH_LOGIN_AD_TROCAR_SENHA);
            case DESATIVADA -> exception(AUTH_LOGIN_AD_DESATIVADA);
            case CONTA_VENCIDA -> exception(AUTH_LOGIN_AD_CONTA_VENCIDA);
            case FORA_DO_HORARIO -> exception(AUTH_LOGIN_AD_FORA_DO_HORARIO);
            case INDISPONIVEL -> exception(AUTH_LOGIN_AD_INDISPONIVEL);
        };
    }

    @Override
    @DataPermission(enable = false)
    public AuthLoginRespVO login(AuthLoginReqVO reqVO) {
        // 校验验证码
        validateCaptcha(reqVO);

        // 使用账号密码，进行登录
        AdminUserDO user = authenticate(reqVO.getUsername(), reqVO.getPassword());

        // 如果 socialType 非空，说明需要绑定社交用户
        if (reqVO.getSocialType() != null) {
            socialUserService.bindSocialUser(new SocialUserBindReqDTO(user.getId(), getUserType().getValue(),
                    reqVO.getSocialType(), reqVO.getSocialCode(), reqVO.getSocialState()));
        }
        // 创建 Token 令牌，记录登录日志（CTI: ou pede o segundo fator）
        return concluirLogin(user, reqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME);
    }

    @Override
    @DataPermission(enable = false)
    public AuthLoginRespVO loginSegundoFator(AuthMfaLoginReqVO reqVO) {
        String chave = CHAVE_DESAFIO_MFA + reqVO.getDesafio();
        Map<Object, Object> desafio = stringRedisTemplate.opsForHash().entries(chave);
        if (desafio.isEmpty() || segundoFator == null) {
            throw exception(AUTH_MFA_DESAFIO_INVALIDO);
        }
        Long userId = Long.valueOf((String) desafio.get("userId"));
        String username = (String) desafio.get("username");
        LoginLogTypeEnum logType = LoginLogTypeEnum.valueOf((String) desafio.get("logType"));
        Long tentativas = stringRedisTemplate.opsForHash().increment(chave, "tentativas", 1);
        if (tentativas > TENTATIVAS_MFA) {
            stringRedisTemplate.delete(chave);
            throw exception(AUTH_MFA_DESAFIO_INVALIDO);
        }
        if (!segundoFator.verificar(userId, reqVO.getCodigo())) {
            registrarEvento(EventosSeguranca.LOGIN_MFA_FALHA, userId, username, Map.of("tentativa", tentativas));
            createLoginLog(userId, username, logType, LoginResultEnum.BAD_CREDENTIALS);
            if (tentativas >= TENTATIVAS_MFA) {
                stringRedisTemplate.delete(chave);
            }
            throw exception(AUTH_MFA_CODIGO_INVALIDO);
        }
        // apagar antes de emitir o token: o mesmo desafio não serve para dois logins
        if (!Boolean.TRUE.equals(stringRedisTemplate.delete(chave))) {
            throw exception(AUTH_MFA_DESAFIO_INVALIDO);
        }
        AdminUserDO user = userService.getUser(userId);
        if (user == null) {
            throw exception(AUTH_MFA_DESAFIO_INVALIDO);
        }
        return createTokenAfterLoginSuccess(user, username, logType);
    }

    /** CTI: quem tem segundo fator ativo recebe um desafio em vez dos tokens. */
    private AuthLoginRespVO concluirLogin(AdminUserDO user, String username, LoginLogTypeEnum logType) {
        if (segundoFator == null || !segundoFator.exige(user.getId())) {
            return createTokenAfterLoginSuccess(user, username, logType);
        }
        validateUserStatus(user, username, logType);
        String desafio = IdUtil.fastSimpleUUID();
        String chave = CHAVE_DESAFIO_MFA + desafio;
        stringRedisTemplate.opsForHash().putAll(chave, Map.of("userId", String.valueOf(user.getId()),
                "username", username, "logType", logType.name(), "tentativas", "0"));
        stringRedisTemplate.expire(chave, VALIDADE_DESAFIO_MFA);
        registrarEvento(EventosSeguranca.LOGIN_MFA_PENDENTE, user.getId(), username, Map.of("tipo", logType.name()));
        return AuthLoginRespVO.builder().mfaPendente(true).desafioMfa(desafio).build();
    }

    private void validarLoginAlternativo() {
        if (!loginAlternativo) {
            throw exception(AUTH_LOGIN_ALTERNATIVO_DESLIGADO);
        }
    }

    private void registrarEvento(String acao, Long userId, String usuario, Map<String, Object> detalhes) {
        if (eventosSeguranca == null) {
            return;
        }
        try {
            eventosSeguranca.registrar(acao, userId, usuario, detalhes);
        } catch (Exception e) {
            log.error("[registrarEvento][falha ao auditar {} de {}]", acao, usuario, e);
        }
    }

    @Override
    public void sendSmsCode(AuthSmsSendReqVO reqVO) {
        validarLoginAlternativo();
        // 如果是重置密码场景，需要校验图形验证码是否正确
        if (Objects.equals(SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene(), reqVO.getScene())) {
            ResponseModel response = doValidateCaptcha(reqVO);
            if (!response.isSuccess()) {
                throw exception(AUTH_REGISTER_CAPTCHA_CODE_ERROR, response.getRepMsg());
            }
        }

        // 登录场景，验证是否存在
        if (userService.getUserByMobile(reqVO.getMobile()) == null) {
            throw exception(AUTH_MOBILE_NOT_EXISTS);
        }
        // 发送验证码
        smsCodeApi.sendSmsCode(AuthConvert.INSTANCE.convert(reqVO).setCreateIp(getClientIP()));
    }

    @Override
    public AuthLoginRespVO smsLogin(AuthSmsLoginReqVO reqVO) {
        validarLoginAlternativo();
        // 校验验证码
        smsCodeApi.useSmsCode(AuthConvert.INSTANCE.convert(reqVO, SmsSceneEnum.ADMIN_MEMBER_LOGIN.getScene(), getClientIP()));

        // 获得用户信息
        AdminUserDO user = userService.getUserByMobile(reqVO.getMobile());
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }

        // 创建 Token 令牌，记录登录日志
        return concluirLogin(user, reqVO.getMobile(), LoginLogTypeEnum.LOGIN_MOBILE);
    }

    private void createLoginLog(Long userId, String username,
                                LoginLogTypeEnum logTypeEnum, LoginResultEnum loginResult) {
        // 插入登录日志
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(logTypeEnum.getType());
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(getUserType().getValue());
        reqDTO.setUsername(username);
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(ServletUtils.getClientIP());
        reqDTO.setResult(loginResult.getResult());
        loginLogService.createLoginLog(reqDTO);
        registrarEvento(Objects.equals(LoginResultEnum.SUCCESS.getResult(), loginResult.getResult())
                        ? EventosSeguranca.LOGIN_SUCESSO : EventosSeguranca.LOGIN_FALHA, userId, username,
                Map.of("tipo", logTypeEnum.name(), "resultado", loginResult.name()));
        // 更新最后登录时间
        if (userId != null && Objects.equals(LoginResultEnum.SUCCESS.getResult(), loginResult.getResult())) {
            userService.updateUserLogin(userId, ServletUtils.getClientIP());
        }
    }

    @Override
    public AuthLoginRespVO socialLogin(AuthSocialLoginReqVO reqVO) {
        validarLoginAlternativo();
        // 使用 code 授权码，进行登录。然后，获得到绑定的用户编号
        SocialUserRespDTO socialUser = socialUserService.getSocialUserByCode(UserTypeEnum.ADMIN.getValue(), reqVO.getType(),
                reqVO.getCode(), reqVO.getState());
        if (socialUser == null || socialUser.getUserId() == null) {
            throw exception(AUTH_THIRD_LOGIN_NOT_BIND);
        }

        // 获得用户
        AdminUserDO user = userService.getUser(socialUser.getUserId());
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }

        // 创建 Token 令牌，记录登录日志
        return concluirLogin(user, user.getUsername(), LoginLogTypeEnum.LOGIN_SOCIAL);
    }

    @VisibleForTesting
    void validateCaptcha(AuthLoginReqVO reqVO) {
        ResponseModel response = doValidateCaptcha(reqVO);
        // 校验验证码
        if (!response.isSuccess()) {
            // 创建登录失败日志（验证码不正确)
            createLoginLog(null, reqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME, LoginResultEnum.CAPTCHA_CODE_ERROR);
            throw exception(AUTH_LOGIN_CAPTCHA_CODE_ERROR, response.getRepMsg());
        }
    }

    private ResponseModel doValidateCaptcha(CaptchaVerificationReqVO reqVO) {
        // 如果验证码关闭，则不进行校验
        if (!captchaEnable) {
            return ResponseModel.success();
        }
        ValidationUtils.validate(validator, reqVO, CaptchaVerificationReqVO.CodeEnableGroup.class);
        CaptchaVO captchaVO = new CaptchaVO();
        captchaVO.setCaptchaVerification(reqVO.getCaptchaVerification());
        return captchaService.verification(captchaVO);
    }

    private AuthLoginRespVO createTokenAfterLoginSuccess(AdminUserDO user, String username, LoginLogTypeEnum logType) {
        // 统一校验用户状态，避免短信、社交等登录方式遗漏
        validateUserStatus(user, username, logType);

        // 插入登陆日志
        createLoginLog(user.getId(), username, logType, LoginResultEnum.SUCCESS);
        // 创建访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.createAccessToken(user.getId(), getUserType().getValue(),
                OAuth2ClientConstants.CLIENT_ID_DEFAULT, null);
        // 构建返回结果
        return BeanUtils.toBean(accessTokenDO, AuthLoginRespVO.class);
    }

    private void validateUserStatus(AdminUserDO user, String username, LoginLogTypeEnum logType) {
        if (CommonStatusEnum.isDisable(user.getStatus())) {
            createLoginLog(user.getId(), username, logType, LoginResultEnum.USER_DISABLED);
            throw exception(AUTH_LOGIN_USER_DISABLED);
        }
    }

    @Override
    public AuthLoginRespVO refreshToken(String refreshToken) {
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.refreshAccessToken(refreshToken, OAuth2ClientConstants.CLIENT_ID_DEFAULT);
        return BeanUtils.toBean(accessTokenDO, AuthLoginRespVO.class);
    }

    @Override
    public void logout(String token, Integer logType) {
        // 删除访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.removeAccessToken(token);
        if (accessTokenDO == null) {
            return;
        }
        // 删除成功，则记录登出日志
        createLogoutLog(accessTokenDO.getUserId(), accessTokenDO.getUserType(), logType);
        registrarEvento(EventosSeguranca.LOGOUT, accessTokenDO.getUserId(), null, Map.of());
    }

    private void createLogoutLog(Long userId, Integer userType, Integer logType) {
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(logType);
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(userType);
        if (ObjectUtil.equal(getUserType().getValue(), userType)) {
            reqDTO.setUsername(getUsername(userId));
        } else {
            reqDTO.setUsername(memberService.getMemberUserMobile(userId));
        }
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(ServletUtils.getClientIP());
        reqDTO.setResult(LoginResultEnum.SUCCESS.getResult());
        loginLogService.createLoginLog(reqDTO);
    }

    private String getUsername(Long userId) {
        if (userId == null) {
            return null;
        }
        AdminUserDO user = userService.getUser(userId);
        return user != null ? user.getUsername() : null;
    }

    private UserTypeEnum getUserType() {
        return UserTypeEnum.ADMIN;
    }

    @Override
    public AuthLoginRespVO register(AuthRegisterReqVO registerReqVO) {
        validarLoginAlternativo();
        // 1. 校验验证码
        validateCaptcha(registerReqVO);

        // 2. 校验用户名是否已存在
        AdminUserDO user = userService.registerUser(registerReqVO);

        // 3. 创建 Token 令牌，记录登录日志
        return concluirLogin(user, registerReqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME);
    }

    @VisibleForTesting
    void validateCaptcha(AuthRegisterReqVO reqVO) {
        ResponseModel response = doValidateCaptcha(reqVO);
        // 验证不通过
        if (!response.isSuccess()) {
            throw exception(AUTH_REGISTER_CAPTCHA_CODE_ERROR, response.getRepMsg());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(AuthResetPasswordReqVO reqVO) {
        validarLoginAlternativo();
        AdminUserDO userByMobile = userService.getUserByMobile(reqVO.getMobile());
        if (userByMobile == null) {
            throw exception(USER_MOBILE_NOT_EXISTS);
        }

        smsCodeApi.useSmsCode(new SmsCodeUseReqDTO()
                .setCode(reqVO.getCode())
                .setMobile(reqVO.getMobile())
                .setScene(SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene())
                .setUsedIp(getClientIP())
        );

        userService.updateUserPassword(userByMobile.getId(), reqVO.getPassword());
    }
}
