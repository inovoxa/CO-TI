package cn.iocoder.yudao.module.logs.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.logs.service.HistoricoNavegadorService;
import cn.iocoder.yudao.module.logs.service.NavegacaoService;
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

@Tag(name = "CO-TI - Logs: navegação na internet (FortiGate)")
@RestController
@RequestMapping("/logs/navegacao")
@Validated
public class NavegacaoController {

    private static final String VER = "@ss.hasPermission('logs:navegacao')";

    @Resource
    private NavegacaoService navegacaoService;

    @PostMapping("/resumo")
    @Operation(summary = "Totais e os sites, categorias e pessoas que mais aparecem no filtro")
    @PreAuthorize(VER)
    public CommonResult<NavegacaoService.Resumo> resumo(@RequestBody NavegacaoService.Filtro filtro) {
        return success(navegacaoService.resumo(filtro, getLoginUserId()));
    }

    @PostMapping("/acessos")
    @Operation(summary = "Acessos do filtro, do mais recente para o mais antigo")
    @PreAuthorize(VER)
    public CommonResult<NavegacaoService.Acessos> acessos(@RequestBody NavegacaoService.Filtro filtro) {
        return success(navegacaoService.acessos(filtro));
    }

    @GetMapping("/unidades")
    @Operation(summary = "Unidades com faixa de IP, para o filtro")
    @PreAuthorize(VER)
    public CommonResult<List<NavegacaoService.Unidade>> unidades() {
        return success(navegacaoService.unidades());
    }

    /** Relatório em PDF do filtro da tela, com o cabeçalho do órgão; fica na auditoria. */
    @GetMapping("/relatorio")
    @Operation(summary = "Relatório de Navegação em PDF do filtro")
    @PreAuthorize(VER)
    public void relatorio(@ModelAttribute NavegacaoService.Filtro filtro, HttpServletResponse resposta) throws IOException {
        HistoricoNavegadorService.Relatorio r = navegacaoService.relatorio(filtro, getLoginUserId());
        Pdf.responder(resposta, r.arquivo(), r.pdf());
    }

    /** Só o perfil Administrador (regra das planilhas); fica na auditoria. */
    @GetMapping("/exportar")
    @Operation(summary = "Planilha dos acessos do filtro")
    @PreAuthorize(VER)
    public void exportar(@ModelAttribute NavegacaoService.Filtro filtro, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "navegacao.xlsx", navegacaoService.exportar(filtro, getLoginUserId()));
    }

}
