package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.CELULAR_DE_OUTRA_PESSOA;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.CELULAR_INVALIDO;

/**
 * O celular de contato dos formulários e o do perfil são o mesmo dado: o perfil é a fonte. O formulário vem preenchido
 * com ele; quando o perfil está vazio, o número digitado vai para o perfil; quando é outro, a pessoa decide se atualiza.
 *
 * <p>Só vale a pergunta {@value #CAMPO} ("Celular para contato"). "Telefone da unidade" é da unidade, e o celular dos
 * formulários de conta (criação, reset de senha) é de quem recebe o acesso, não de quem pede.
 */
@Slf4j
@Service
public class CelularDoPerfil {

    public static final String CAMPO = "celular_contato";

    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;

    /** Só os dígitos; null se não é celular brasileiro com DDD (11 dígitos, o terceiro é 9). */
    static String celular(String texto) {
        if (texto == null) {
            return null;
        }
        String d = texto.replaceAll("\\D", "");
        if (d.length() == 13 && d.startsWith("55")) {
            d = d.substring(2);
        }
        return d.length() == 11 && d.charAt(2) == '9' && d.charAt(0) != '0' ? d : null;
    }

    /** O celular do perfil, só os dígitos (o formulário pede assim); null se não tem. */
    @DataPermission(enable = false)
    public String doPerfil(Long userId) {
        AdminUserDO u = adminUserMapper.selectById(userId);
        return u == null ? null : celular(u.getMobile());
    }

    /**
     * Depois de enviar o formulário: perfil sem celular recebe o digitado. Não lança erro (o chamado já foi aberto).
     *
     * @return true se gravou no perfil
     */
    @DataPermission(enable = false)
    public boolean preencherSeVazio(Long userId, Map<String, ?> respostas) {
        Object valor = respostas == null ? null : respostas.get(CAMPO);
        String novo = valor == null ? null : celular(valor.toString());
        if (novo == null) {
            return false;
        }
        try {
            AdminUserDO u = adminUserMapper.selectById(userId);
            if (u == null || (u.getMobile() != null && !u.getMobile().isBlank()) || deOutraPessoa(userId, novo)) {
                return false;
            }
            gravar(userId, novo);
            return true;
        } catch (Exception e) {
            log.warn("[preencherSeVazio][usuário {}: {}]", userId, e.getMessage());
            return false;
        }
    }

    /** A pessoa confirmou: troca o celular do próprio perfil. */
    @DataPermission(enable = false)
    public void atualizar(Long userId, String texto) {
        String novo = celular(texto);
        if (novo == null) {
            throw exception(CELULAR_INVALIDO);
        }
        if (deOutraPessoa(userId, novo)) {
            throw exception(CELULAR_DE_OUTRA_PESSOA);
        }
        if (!Objects.equals(doPerfil(userId), novo)) {
            gravar(userId, novo);
        }
    }

    private void gravar(Long userId, String celular) {
        AdminUserDO u = new AdminUserDO();
        u.setId(userId);
        u.setMobile(celular);
        adminUserMapper.updateById(u);
    }

    /** O cadastro guarda o celular com ou sem máscara: compara só os dígitos. */
    private boolean deOutraPessoa(Long userId, String celular) {
        Integer n = jdbcTemplate.queryForObject("SELECT count(*) FROM system_users WHERE deleted = 0 AND id <> ? "
                + "AND right(regexp_replace(coalesce(mobile, ''), '\\D', '', 'g'), 11) = ?", Integer.class, userId, celular);
        return n != null && n > 0;
    }

}
