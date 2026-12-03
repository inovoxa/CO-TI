package cn.iocoder.yudao.module.itsm.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.TermoVOs;
import cn.iocoder.yudao.module.itsm.service.TermoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * Termo de responsabilidade digital. "Meus termos" vale para qualquer pessoa logada e só mostra os termos dela; o resto é
 * da equipe do estoque.
 */
@Tag(name = "CO-TI - Termos de responsabilidade")
@RestController
@RequestMapping("/itsm/termo")
@Validated
public class TermoController {

    @Resource
    private TermoService termoService;

    // ------------------------------------------------------------------ a pessoa

    @GetMapping("/meus")
    @Operation(summary = "Os termos da pessoa logada (pendentes primeiro)")
    public CommonResult<List<TermoVOs.Resp>> meus() {
        return success(termoService.meus(getLoginUserId()));
    }

    @GetMapping("/meus/pendentes")
    @Operation(summary = "Quantos termos a pessoa logada tem para assinar")
    public CommonResult<Long> meusPendentes() {
        return success(termoService.meusPendentes(getLoginUserId()));
    }

    @GetMapping("/meu")
    @Operation(summary = "Um termo da pessoa logada, com o texto")
    public CommonResult<TermoVOs.Resp> meu(@RequestParam("id") Long id) {
        return success(termoService.meu(id, getLoginUserId()));
    }

    @PostMapping("/assinar")
    @Operation(summary = "A pessoa logada assina o próprio termo (guarda data, IP e navegador)")
    public CommonResult<TermoVOs.Resp> assinar(@Valid @RequestBody TermoVOs.AssinarReq req, HttpServletRequest http) {
        return success(termoService.assinar(req, getLoginUserId(), ServletUtils.getClientIP(http), http.getHeader("User-Agent")));
    }

    // ------------------------------------------------------------------ a equipe do estoque

    @GetMapping("/page")
    @Operation(summary = "Termos (filtro por situação, pessoa, item ou código de verificação)")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:query')")
    public CommonResult<PageResult<TermoVOs.Resp>> pagina(@Valid TermoVOs.PaginaReq req) {
        return success(termoService.pagina(req));
    }

    @GetMapping("/get")
    @Operation(summary = "Um termo, com o texto e o registro da assinatura")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:query')")
    public CommonResult<TermoVOs.Resp> obter(@RequestParam("id") Long id) {
        return success(termoService.obter(id));
    }

    @GetMapping("/contagens")
    @Operation(summary = "Pendentes, atrasados e assinados")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:query')")
    public CommonResult<TermoVOs.Contagens> contagens() {
        return success(termoService.contagens());
    }

    @PostMapping("/cancelar")
    @Operation(summary = "Cancelar um termo pendente (ex.: entregue para a pessoa errada)")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:update')")
    public CommonResult<Boolean> cancelar(@Valid @RequestBody TermoVOs.CancelarReq req) {
        termoService.cancelar(req, getLoginUserId());
        return success(true);
    }

    @PostMapping("/reavisar")
    @Operation(summary = "Avisar de novo a pessoa (sino e e-mail)")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:update')")
    public CommonResult<Boolean> reavisar(@RequestParam("id") Long id) {
        termoService.reavisar(id);
        return success(true);
    }

    @GetMapping("/exportar")
    @Operation(summary = "Planilha dos termos do filtro (sem o texto)")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:query')")
    public void exportar(@Valid TermoVOs.PaginaReq req, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "termos-de-responsabilidade.xlsx", termoService.planilha(req));
    }

    @GetMapping("/texto")
    @Operation(summary = "Texto do termo usado nas próximas retiradas")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:query')")
    public CommonResult<String> texto() {
        return success(termoService.texto());
    }

    @PutMapping("/texto")
    @Operation(summary = "Trocar o texto do termo (vale para os próximos; vazio volta ao padrão)")
    @PreAuthorize("@ss.hasPermission('itsm:estoque:update')")
    public CommonResult<Boolean> salvarTexto(@Valid @RequestBody TermoVOs.TextoReq req) {
        termoService.salvarTexto(req.getTexto(), getLoginUserId());
        return success(true);
    }

}
