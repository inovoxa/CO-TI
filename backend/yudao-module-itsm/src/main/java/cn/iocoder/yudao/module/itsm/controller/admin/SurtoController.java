package cn.iocoder.yudao.module.itsm.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SurtoVOs;
import cn.iocoder.yudao.module.itsm.service.SurtoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CO-TI - Problema em massa na unidade")
@RestController
@RequestMapping("/itsm/surto")
@Validated
public class SurtoController {

    @Resource
    private SurtoService surtoService;

    @GetMapping("/grupos")
    @Operation(summary = "Chamados recentes da mesma unidade sobre o mesmo assunto")
    @PreAuthorize("@ss.hasPermission('itsm:chamado:query')")
    public CommonResult<List<SurtoVOs.Grupo>> grupos() {
        return success(surtoService.grupos());
    }

    @PostMapping("/agrupar")
    @Operation(summary = "Juntar os chamados num problema (novo ou existente)")
    @PreAuthorize("@ss.hasPermission('itsm:problema:update')")
    public CommonResult<Long> agrupar(@Valid @RequestBody SurtoVOs.AgruparReq req) {
        return success(surtoService.agrupar(req, getLoginUserId()));
    }

}
