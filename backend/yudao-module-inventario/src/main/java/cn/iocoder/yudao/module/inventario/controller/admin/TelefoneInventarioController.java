package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.service.TelefoneInventarioService;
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

@Tag(name = "CO-TI - Inventário: telefones")
@RestController
@RequestMapping("/inventario/telefone")
@Validated
public class TelefoneInventarioController {

    @Resource
    private TelefoneInventarioService telefoneInventarioService;

    @GetMapping("/page")
    @Operation(summary = "Telefones (ativos do tipo telefone), com onde cada um foi visto na rede e a porta do switch")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PageResult<AtivoVOs.Resp>> pagina(@Valid AtivoVOs.PaginaReq req) {
        return success(telefoneInventarioService.pagina(req));
    }

    @GetMapping("/contagens")
    @Operation(summary = "Totais dos atalhos (sem ramal, sem sinal) e quantos telefones a rede achou sem cadastro")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<Map<String, Object>> contagens() {
        return success(telefoneInventarioService.contagens());
    }

    @GetMapping("/exportar")
    @Operation(summary = "Telefones em planilha, com os filtros da tela (é o mesmo formato da importação)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@Valid AtivoVOs.PaginaReq req, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "telefones.xlsx", telefoneInventarioService.exportar(req, getLoginUserId()));
    }

    @PostMapping("/importar/analisar")
    @Operation(summary = "Prévia da planilha: o que será adicionado e atualizado, sem gravar nada")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ImportacaoVOs.Previa> analisar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(telefoneInventarioService.analisar(entrada));
        }
    }

    @PostMapping("/importar")
    @Operation(summary = "Aplicar a planilha; os telefones ausentes indicados em removerIds ficam como Baixado")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ImportacaoVOs.Resultado> importar(@RequestParam("arquivo") MultipartFile arquivo,
                                                         @RequestParam(value = "removerIds", required = false) List<Long> removerIds) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(telefoneInventarioService.importar(entrada, removerIds, getLoginUserId()));
        }
    }

}
