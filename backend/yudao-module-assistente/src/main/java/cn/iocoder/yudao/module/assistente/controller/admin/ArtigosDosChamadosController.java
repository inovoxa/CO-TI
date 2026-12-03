package cn.iocoder.yudao.module.assistente.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.PessoaRateLimiterKeyResolver;
import cn.iocoder.yudao.module.assistente.service.ArtigosDosChamadosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** Base de conhecimento a partir dos chamados resolvidos (tela Base de conhecimento → Sugestões dos chamados). */
@Tag(name = "CO-TI - Base de conhecimento: artigos a partir dos chamados")
@RestController
@RequestMapping("/assistente/kb-chamados")
@Validated
public class ArtigosDosChamadosController {

    @Resource
    private ArtigosDosChamadosService artigosDosChamadosService;

    @Data
    public static class GerarReq {
        @NotEmpty
        @Size(max = 10)
        private List<Long> chamados;
    }

    @GetMapping("/sugestoes")
    @Operation(summary = "Problemas que se repetem nos chamados resolvidos dos últimos 90 dias")
    @PreAuthorize("@ss.hasPermission('itsm:kb:update')")
    public CommonResult<List<ArtigosDosChamadosService.Grupo>> sugestoes() {
        return success(artigosDosChamadosService.sugestoes());
    }

    @PostMapping("/gerar")
    @Operation(summary = "Rascunho de artigo escrito pela IA a partir dos chamados (não publicado)")
    @PreAuthorize("@ss.hasPermission('itsm:kb:update')")
    @RateLimiter(time = 60, count = 6, keyResolver = PessoaRateLimiterKeyResolver.class)
    public CommonResult<Long> gerar(@Valid @RequestBody GerarReq req) {
        return success(artigosDosChamadosService.gerar(req.getChamados(), getLoginUserId()));
    }

}
