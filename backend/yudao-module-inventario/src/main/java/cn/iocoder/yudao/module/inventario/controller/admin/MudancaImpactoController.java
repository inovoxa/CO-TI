package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.MudancaImpactoVOs;
import cn.iocoder.yudao.module.inventario.service.MudancaImpactoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CO-TI - Inventário: equipamentos afetados por uma mudança")
@RestController
@RequestMapping("/inventario/mudanca-impacto")
@Validated
public class MudancaImpactoController {

    @Resource
    private MudancaImpactoService mudancaImpactoService;

    @GetMapping("/get")
    @Operation(summary = "Equipamentos da mudança, o que fica sem rede por causa deles e os monitores que entram em manutenção")
    @PreAuthorize("@ss.hasPermission('itsm:mudanca:query')")
    public CommonResult<MudancaImpactoVOs.Resumo> obter(@RequestParam("mudancaId") Long mudancaId) {
        return success(mudancaImpactoService.resumo(mudancaId, getLoginUserId()));
    }

    @PostMapping("/equipamento")
    @Operation(summary = "Inclui um equipamento na mudança")
    @PreAuthorize("@ss.hasPermission('itsm:mudanca:update')")
    public CommonResult<Boolean> incluir(@Valid @RequestBody MudancaImpactoVOs.IncluirReq req) {
        mudancaImpactoService.incluir(req, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/equipamento")
    @Operation(summary = "Tira um equipamento da mudança")
    @PreAuthorize("@ss.hasPermission('itsm:mudanca:update')")
    public CommonResult<Boolean> tirar(@RequestParam("mudancaId") Long mudancaId, @RequestParam("ativoId") Long ativoId) {
        mudancaImpactoService.tirar(mudancaId, ativoId, getLoginUserId());
        return success(true);
    }

    @GetMapping("/exportar")
    @Operation(summary = "Impacto da mudança em planilha: equipamentos, afetados, pessoas e monitores")
    @PreAuthorize("@ss.hasPermission('itsm:mudanca:query')")
    public void exportar(@RequestParam("mudancaId") Long mudancaId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "mudanca-" + mudancaId + "-impacto.xlsx", mudancaImpactoService.exportar(mudancaId, getLoginUserId()));
    }

}
