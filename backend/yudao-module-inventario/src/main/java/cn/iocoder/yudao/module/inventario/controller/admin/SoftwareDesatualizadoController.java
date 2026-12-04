package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SoftwareDesatualizadoVOs;
import cn.iocoder.yudao.module.inventario.service.SoftwareDesatualizadoService;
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

@Tag(name = "CO-TI - Inventário: softwares desatualizados")
@RestController
@RequestMapping("/inventario/software-desatualizado")
@Validated
public class SoftwareDesatualizadoController {

    @Resource
    private SoftwareDesatualizadoService softwareDesatualizadoService;

    @GetMapping
    @Operation(summary = "Softwares desatualizados e sem suporte nos computadores em uso, com o resumo das regras")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<SoftwareDesatualizadoVOs.Resultado> resultado(@RequestParam(value = "deptId", required = false) Long deptId,
                                                                     @RequestParam(value = "regraId", required = false) Long regraId) {
        return success(softwareDesatualizadoService.resultado(deptId, regraId));
    }

    @GetMapping("/recentes")
    @Operation(summary = "Softwares que apareceram pela primeira vez nos computadores nos últimos dias")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<java.util.List<SoftwareDesatualizadoVOs.Recente>> recentes(
            @RequestParam(value = "deptId", required = false) Long deptId,
            @RequestParam(value = "dias", required = false, defaultValue = "7") Integer dias) {
        return success(softwareDesatualizadoService.recentes(deptId, dias));
    }

    @GetMapping("/exportar")
    @Operation(summary = "Planilha com todos os problemas do filtro")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@RequestParam(value = "deptId", required = false) Long deptId,
                         @RequestParam(value = "regraId", required = false) Long regraId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "softwares-desatualizados.xlsx", softwareDesatualizadoService.planilha(deptId, regraId));
    }

    @PostMapping("/regra")
    @Operation(summary = "Criar ou alterar uma regra")
    @PreAuthorize("@ss.hasPermission('inventario:alerta:update')")
    public CommonResult<Long> salvar(@Valid @RequestBody SoftwareDesatualizadoVOs.Regra req) {
        return success(softwareDesatualizadoService.salvar(req, getLoginUserId()));
    }

    @DeleteMapping("/regra")
    @Operation(summary = "Excluir uma regra")
    @PreAuthorize("@ss.hasPermission('inventario:alerta:update')")
    public CommonResult<Boolean> excluir(@RequestParam("id") Long id) {
        softwareDesatualizadoService.excluir(id, getLoginUserId());
        return success(true);
    }

}
