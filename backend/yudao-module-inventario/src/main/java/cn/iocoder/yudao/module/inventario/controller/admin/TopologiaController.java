package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.TopologiaVOs;
import cn.iocoder.yudao.module.inventario.service.TopologiaPosicaoService;
import cn.iocoder.yudao.module.inventario.service.TopologiaService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CO-TI - Inventário: topologia da unidade")
@RestController
@RequestMapping("/inventario/topologia")
@Validated
public class TopologiaController {

    @Resource
    private TopologiaService topologiaService;
    @Resource
    private TopologiaPosicaoService topologiaPosicaoService;

    @GetMapping("/unidade")
    @Operation(summary = "Árvore de equipamentos da unidade pelas portas dos switches, com o estado dos monitores e os MACs desconhecidos")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<TopologiaVOs.Topologia> unidade(@RequestParam("deptId") Long deptId) {
        TopologiaVOs.Topologia t = topologiaService.unidade(deptId);
        t.setPosicoes(topologiaPosicaoService.listar(deptId));
        return success(t);
    }

    @GetMapping("/exportar")
    @Operation(summary = "Topologia da unidade em planilha: equipamentos e desconhecidos")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@RequestParam("deptId") Long deptId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "topologia.xlsx", topologiaService.exportar(deptId, getLoginUserId()));
    }

    // ---- desenho arrumado à mão: arrastar grava só a posição; as ligações continuam vindo do SNMP

    @PutMapping("/posicoes")
    @Operation(summary = "Grava a posição dos elementos arrastados no desenho da unidade")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Boolean> salvarPosicoes(@Valid @RequestBody TopologiaVOs.SalvarPosicoes pedido) {
        topologiaPosicaoService.salvar(pedido, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/posicoes")
    @Operation(summary = "Reorganizar: apaga as posições da unidade, que volta para a arrumação automática")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Integer> reorganizar(@RequestParam("deptId") Long deptId) {
        return success(topologiaPosicaoService.reorganizar(deptId, getLoginUserId()));
    }

    @GetMapping("/posicoes/exportar")
    @Operation(summary = "Posições arrumadas da unidade em planilha (Chave, Elemento, X, Y)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportarPosicoes(@RequestParam("deptId") Long deptId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "topologia-posicoes.xlsx", topologiaPosicaoService.exportar(deptId, getLoginUserId()));
    }

    @PostMapping("/posicoes/importar/analisar")
    @Operation(summary = "Prévia da planilha de posições: o que entra, muda e volta para a arrumação automática, sem gravar")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ImportacaoVOs.Previa> analisarPosicoes(@RequestParam("deptId") Long deptId,
                                                              @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(topologiaPosicaoService.analisar(deptId, entrada));
        }
    }

    @PostMapping("/posicoes/importar")
    @Operation(summary = "Aplica a planilha de posições; só voltam para a arrumação automática as ausentes em removerIds")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ImportacaoVOs.Resultado> importarPosicoes(@RequestParam("deptId") Long deptId,
                                                                 @RequestParam("arquivo") MultipartFile arquivo,
                                                                 @RequestParam(value = "removerIds", required = false) List<Long> removerIds) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(topologiaPosicaoService.importar(deptId, entrada, removerIds, getLoginUserId()));
        }
    }

}
