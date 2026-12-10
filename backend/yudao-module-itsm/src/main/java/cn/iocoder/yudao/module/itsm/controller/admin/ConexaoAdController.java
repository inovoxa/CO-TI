package cn.iocoder.yudao.module.itsm.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSsh;
import cn.iocoder.yudao.module.itsm.service.ConexaoAdSshService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.CONEXAO_AD_INVALIDA;

/** Tela "Conexão SSH com o AD": onde e como o CO-TI roda o script do AD, sem variáveis de ambiente nem reinício. */
@Tag(name = "CO-TI - ITSM - Conexão SSH com o AD")
@RestController
@RequestMapping("/itsm/conexao-ad")
@Validated
public class ConexaoAdController {

    @Resource
    private ConexaoAdSshService conexao;
    @Resource
    private AuditoriaService auditoria;

    @Data
    public static class Pedido {
        @NotNull
        @Valid
        private ConexaoAdSshService.Dados dados;
        @Size(max = 500)
        private String senha;
        @Size(max = 20_000)
        private String chavePrivada;
        @Size(max = 20_000)
        private String chaveGerada;

        ConexaoAdSshService.Segredos segredos() {
            ConexaoAdSshService.Segredos s = new ConexaoAdSshService.Segredos();
            s.setSenha(senha);
            s.setChavePrivada(chavePrivada);
            s.setChaveGerada(chaveGerada);
            return s;
        }
    }

    @Data
    public static class Servidor {
        @NotNull
        @Size(max = 255)
        private String host;
        private Integer porta;
    }

    @GetMapping
    @Operation(summary = "Configuração em vigor (sem chave privada nem senha)")
    @PreAuthorize("@ss.hasPermission('itsm:conexao-ad:query')")
    public CommonResult<ConexaoAdSshService.Tela> obter() {
        return success(conexao.tela());
    }

    @PutMapping
    @Operation(summary = "Salva e aplica na hora")
    @PreAuthorize("@ss.hasPermission('itsm:conexao-ad:update')")
    public CommonResult<Boolean> salvar(@Valid @RequestBody Pedido req) {
        Long userId = getLoginUserId();
        List<String> mudou;
        try {
            mudou = conexao.salvar(req.getDados(), req.segredos(), String.valueOf(userId));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw exception(CONEXAO_AD_INVALIDA, e.getMessage());
        }
        auditoria.registrar("ad.conexao_alterada", userId, null, Map.of("campos", mudou));
        return success(true);
    }

    @PostMapping("/testar")
    @Operation(summary = "Testa o que está na tela, sem salvar e sem alterar nada no AD")
    @PreAuthorize("@ss.hasPermission('itsm:conexao-ad:update')")
    public CommonResult<ConexaoAdSshService.Teste> testar(@Valid @RequestBody Pedido req) {
        try {
            return success(conexao.testar(req.getDados(), req.segredos()));
        } catch (IllegalArgumentException e) {
            return success(new ConexaoAdSshService.Teste(false, List.of(), e.getMessage()));
        }
    }

    @PostMapping("/gerar-chave")
    @Operation(summary = "Gera um par de chaves; só vale depois de salvar")
    @PreAuthorize("@ss.hasPermission('itsm:conexao-ad:update')")
    public CommonResult<ConexaoAdSshService.ChaveGerada> gerarChave() {
        try {
            return success(conexao.gerarChave());
        } catch (IllegalStateException e) {
            throw exception(CONEXAO_AD_INVALIDA, e.getMessage());
        }
    }

    @PostMapping("/chave-servidor")
    @Operation(summary = "A chave que o servidor apresenta, para conferir a impressão digital")
    @PreAuthorize("@ss.hasPermission('itsm:conexao-ad:update')")
    public CommonResult<ExecutorAdSsh.ChaveDoServidor> chaveDoServidor(@Valid @RequestBody Servidor req) {
        try {
            return success(conexao.chaveDoServidor(req.getHost(), req.getPorta()));
        } catch (IllegalArgumentException e) {
            throw exception(CONEXAO_AD_INVALIDA, e.getMessage());
        }
    }

}
