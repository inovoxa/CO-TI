package cn.iocoder.yudao.module.assistente.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.assistente.controller.admin.vo.AnaliseChamadoVOs;
import cn.iocoder.yudao.module.assistente.service.AnaliseChamadoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** Painel "Assistente" no detalhe do chamado (só a equipe técnica). */
@Tag(name = "CO-TI - Assistente: análise do chamado")
@RestController
@RequestMapping("/assistente/chamado")
@Validated
public class AnaliseChamadoController {

    @Resource
    private AnaliseChamadoService analiseChamadoService;

    @GetMapping("/analise")
    @Operation(summary = "Artigos, chamados parecidos resolvidos, quem abriu, equipamento, monitoramento e problema da unidade")
    @PreAuthorize("@ss.hasPermission('itsm:chamado:query')")
    public CommonResult<AnaliseChamadoVOs.Analise> analise(@RequestParam("id") Long id) {
        return success(analiseChamadoService.analisar(id, getLoginUserId()));
    }

}
