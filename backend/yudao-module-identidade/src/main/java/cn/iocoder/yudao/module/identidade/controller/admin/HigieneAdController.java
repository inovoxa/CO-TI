package cn.iocoder.yudao.module.identidade.controller.admin;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.ad.AdIndisponivelException;
import cn.iocoder.yudao.module.identidade.service.HigieneAdService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** Higiene do AD (Infraestrutura → Higiene do AD): só leitura no AD. */
@Tag(name = "CO-TI - Higiene do AD")
@RestController
@RequestMapping("/identidade/higiene-ad")
@Validated
public class HigieneAdController {

    private static final ErrorCode VARREDURA_FALHOU = new ErrorCode(1_099_000_050, "Varredura do AD: {}");

    @Resource
    private HigieneAdService higieneAdService;

    @GetMapping
    @Operation(summary = "Contas com achados na última varredura (sem uso, desativadas no CO-TI, senhas, privilegiadas)")
    @PreAuthorize("@ss.hasPermission('infra:ad:query')")
    public CommonResult<HigieneAdService.Resultado> resultado(@RequestParam(defaultValue = "90") int diasSemLogin,
                                                              @RequestParam(defaultValue = "180") int diasSenha) {
        return success(higieneAdService.resultado(diasSemLogin, diasSenha));
    }

    @PostMapping("/varrer")
    @Operation(summary = "Lê todas as contas do AD agora (só leitura; também roda todo dia de manhã)")
    @PreAuthorize("@ss.hasPermission('infra:ad:update')")
    public CommonResult<Integer> varrer() {
        try {
            return success(higieneAdService.varrer(getLoginUserId()));
        } catch (IllegalStateException | AdIndisponivelException e) {
            throw exception(VARREDURA_FALHOU, e.getMessage());
        }
    }

    @GetMapping("/exportar")
    @Operation(summary = "Higiene do AD em planilha (todas as contas com achado)")
    @PreAuthorize("@ss.hasPermission('infra:ad:query')")
    public void exportar(@RequestParam(defaultValue = "90") int diasSemLogin, @RequestParam(defaultValue = "180") int diasSenha,
                         HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "higiene-ad.xlsx", higieneAdService.exportar(diasSemLogin, diasSenha, getLoginUserId()));
    }

}
