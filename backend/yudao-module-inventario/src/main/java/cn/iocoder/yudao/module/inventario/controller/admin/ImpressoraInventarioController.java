package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.service.ImpressoraInventarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CTI - Inventário: impressoras")
@RestController
@RequestMapping("/inventario/impressora")
@Validated
public class ImpressoraInventarioController {

    @Resource
    private ImpressoraInventarioService impressoraInventarioService;

    @GetMapping("/page")
    @Operation(summary = "Impressoras, com contador, páginas no mês, suprimentos e porta de switch")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PageResult<AtivoVOs.Resp>> pagina(@Valid AtivoVOs.PaginaReq req) {
        return success(impressoraInventarioService.pagina(req));
    }

    @GetMapping("/contagens")
    @Operation(summary = "Totais dos atalhos: todas, suprimento acabando, sem contato")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<Map<String, Object>> contagens() {
        return success(impressoraInventarioService.contagens());
    }

    @GetMapping("/exportar")
    @Operation(summary = "Impressoras em planilha, com os filtros da tela (é o mesmo formato da importação)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@Valid AtivoVOs.PaginaReq req, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "impressoras.xlsx", impressoraInventarioService.exportar(req, getLoginUserId()));
    }

    @PostMapping("/importar/analisar")
    @Operation(summary = "Prévia da planilha: o que será atualizado, sem gravar nada")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ImportacaoVOs.Previa> analisar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(impressoraInventarioService.analisar(entrada));
        }
    }

    @PostMapping("/importar")
    @Operation(summary = "Aplicar a planilha; as impressoras ausentes indicadas em removerIds ficam como Baixado")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ImportacaoVOs.Resultado> importar(@RequestParam("arquivo") MultipartFile arquivo,
                                                         @RequestParam(value = "removerIds", required = false) List<Long> removerIds) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(impressoraInventarioService.importar(entrada, removerIds, getLoginUserId()));
        }
    }

}
