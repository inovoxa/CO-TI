package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.TopologiaVOs;
import cn.iocoder.yudao.module.inventario.service.TopologiaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CO-TI - Inventário: topologia da unidade")
@RestController
@RequestMapping("/inventario/topologia")
@Validated
public class TopologiaController {

    @Resource
    private TopologiaService topologiaService;

    @GetMapping("/unidade")
    @Operation(summary = "Árvore de equipamentos da unidade pelas portas dos switches, com o estado dos monitores e os MACs desconhecidos")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<TopologiaVOs.Topologia> unidade(@RequestParam("deptId") Long deptId) {
        return success(topologiaService.unidade(deptId));
    }

    @GetMapping("/exportar")
    @Operation(summary = "Topologia da unidade em planilha: equipamentos e desconhecidos")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@RequestParam("deptId") Long deptId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "topologia.xlsx", topologiaService.exportar(deptId, getLoginUserId()));
    }

}
