package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SegurancaVOs;
import cn.iocoder.yudao.module.inventario.service.SegurancaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CO-TI - Inventário: segurança e meu computador")
@RestController
@RequestMapping("/inventario")
@Validated
public class SegurancaController {

    @Resource
    private SegurancaService segurancaService;

    @GetMapping("/seguranca")
    @Operation(summary = "Nota de segurança por computador e por unidade")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<SegurancaVOs.Resultado> seguranca(@RequestParam(value = "deptId", required = false) Long deptId) {
        return success(segurancaService.resultado(deptId));
    }

    @GetMapping("/seguranca/exportar")
    @Operation(summary = "Planilha da nota de segurança (computadores e unidades)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@RequestParam(value = "deptId", required = false) Long deptId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "seguranca-dos-computadores.xlsx", segurancaService.planilha(deptId));
    }

    @GetMapping("/meu-computador")
    @Operation(summary = "Os computadores da pessoa logada, com avisos em linguagem simples (portal)")
    public CommonResult<List<SegurancaVOs.MeuComputador>> meuComputador() {
        return success(segurancaService.meus(getLoginUserId()));
    }

}
