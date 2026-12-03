package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.inventario.service.ConferenciaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** Conferência de patrimônio (Inventário → Conferência), feita na unidade pelo celular. */
@Tag(name = "CO-TI - Inventário: conferência de patrimônio")
@RestController
@RequestMapping("/inventario/conferencia")
@Validated
public class ConferenciaController {

    @Resource
    private ConferenciaService conferenciaService;

    @Data
    public static class IniciarReq {
        @NotNull
        private Long deptId;
    }

    @Data
    public static class MarcarReq {
        @NotNull
        private Long itemId;
        @NotBlank
        private String resultado;
        @Size(max = 500)
        private String observacao;
    }

    @Data
    public static class LerReq {
        @NotNull
        private Long conferenciaId;
        @NotBlank
        @Size(max = 100)
        private String codigo;
    }

    @Data
    public static class ConcluirReq {
        @NotNull
        private Long id;
        @Size(max = 500)
        private String observacao;
    }

    @GetMapping("/list")
    @Operation(summary = "Conferências (as abertas primeiro), com as contagens por resultado")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<List<ConferenciaService.Resumo>> listar() {
        return success(conferenciaService.listar());
    }

    @GetMapping("/get")
    @Operation(summary = "Uma conferência e os itens")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<ConferenciaService.Detalhe> obter(@RequestParam("id") Long id) {
        return success(conferenciaService.detalhe(id));
    }

    @PostMapping("/iniciar")
    @Operation(summary = "Abrir a conferência de uma unidade (ou devolver a que já está aberta)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Long> iniciar(@Valid @RequestBody IniciarReq req) {
        return success(conferenciaService.iniciar(req.getDeptId(), getLoginUserId()));
    }

    @PostMapping("/ler")
    @Operation(summary = "Patrimônio, série ou nome lido na unidade")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<ConferenciaService.Leitura> ler(@Valid @RequestBody LerReq req) {
        return success(conferenciaService.ler(req.getConferenciaId(), req.getCodigo(), getLoginUserId()));
    }

    @PostMapping("/marcar")
    @Operation(summary = "Marcar um equipamento como encontrado, não encontrado ou pendente")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Boolean> marcar(@Valid @RequestBody MarcarReq req) {
        conferenciaService.marcar(req.getItemId(), req.getResultado(), req.getObservacao(), getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/item")
    @Operation(summary = "Tirar da lista um item lido por engano")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Boolean> removerItem(@RequestParam("id") Long id) {
        conferenciaService.removerItem(id);
        return success(true);
    }

    @PostMapping("/concluir")
    @Operation(summary = "Concluir: o que ficou pendente vira não encontrado")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Boolean> concluir(@Valid @RequestBody ConcluirReq req) {
        conferenciaService.concluir(req.getId(), req.getObservacao(), getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Desistir de uma conferência aberta")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Boolean> excluir(@RequestParam("id") Long id) {
        conferenciaService.excluir(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/exportar")
    @Operation(summary = "Conferência em planilha")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportar(@RequestParam("id") Long id, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "conferencia.xlsx", conferenciaService.exportar(id, getLoginUserId()));
    }

}
