package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ClientIpRateLimiterKeyResolver;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AcessoRemotoVOs;
import cn.iocoder.yudao.module.inventario.service.AcessoRemotoService;
import cn.iocoder.yudao.module.inventario.service.PlanilhaAcessoRemoto;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Inventário - Acesso remoto")
@RestController
@RequestMapping("/inventario/acesso-remoto")
@Validated
public class AcessoRemotoController {

    @Resource
    private AcessoRemotoService acessoRemotoService;
    @Resource
    private PlanilhaAcessoRemoto planilhaAcessoRemoto;

    @GetMapping("/perfil/lista")
    @Operation(summary = "Perfis de acesso remoto (sem senha: só o nome do segredo do cofre)")
    @PreAuthorize("@ss.hasPermission('inventario:acesso-remoto:query')")
    public CommonResult<List<AcessoRemotoVOs.Perfil>> perfis() {
        return success(acessoRemotoService.listar(false));
    }

    @GetMapping("/programas")
    @Operation(summary = "Programas que o lançador sabe abrir")
    @PreAuthorize("@ss.hasAnyPermissions('inventario:acesso-remoto:query', 'inventario:ativo:update')")
    public CommonResult<List<AcessoRemotoVOs.ProgramaInfo>> programas() {
        return success(AcessoRemotoService.programas());
    }

    @PostMapping("/perfil/salvar")
    @Operation(summary = "Criar ou alterar perfil")
    @PreAuthorize("@ss.hasPermission('inventario:acesso-remoto:update')")
    public CommonResult<Long> salvar(@Valid @RequestBody AcessoRemotoVOs.PerfilSalvar req) {
        return success(acessoRemotoService.salvar(req));
    }

    @DeleteMapping("/perfil/excluir")
    @Operation(summary = "Excluir perfil")
    @PreAuthorize("@ss.hasPermission('inventario:acesso-remoto:update')")
    public CommonResult<Boolean> excluir(@RequestParam("id") Long id) {
        acessoRemotoService.excluir(id);
        return success(true);
    }

    @GetMapping("/opcoes")
    @Operation(summary = "Opções do botão Acesso remoto para uma máquina, com a sugerida pela faixa de IP")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<List<AcessoRemotoVOs.Opcao>> opcoes(@RequestParam("ativoId") Long ativoId) {
        return success(acessoRemotoService.opcoes(ativoId));
    }

    @PostMapping("/resgatar")
    @Operation(summary = "O lançador troca o ticket de uso único pela conexão (sem login: o ticket é a prova)")
    @PermitAll
    @RateLimiter(time = 60, count = 30, keyResolver = ClientIpRateLimiterKeyResolver.class)
    public CommonResult<AcessoRemotoVOs.Conexao> resgatar(@Valid @RequestBody AcessoRemotoVOs.ResgateReq req) {
        return success(acessoRemotoService.resgatar(req.getTicket()));
    }

    @GetMapping("/lancador")
    @Operation(summary = "Lançador para o computador do técnico (.zip), já apontando para este servidor")
    @PreAuthorize("@ss.hasAnyPermissions('inventario:ativo:update', 'inventario:acesso-remoto:query')")
    public ResponseEntity<byte[]> lancador(@RequestParam("servidor") String servidor) throws IOException {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cti-acesso.zip\"")
                .body(acessoRemotoService.lancador(servidor));
    }

    // -------- planilha --------

    @GetMapping("/perfil/exportar")
    @Operation(summary = "Planilha dos perfis (sem senhas)")
    @PreAuthorize("@ss.hasPermission('inventario:acesso-remoto:query')")
    public void exportar(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "acesso-remoto.xlsx", planilhaAcessoRemoto.planilha());
    }

    @PostMapping("/perfil/importar/analisar")
    @Operation(summary = "Prévia da planilha de perfis, sem gravar nada")
    @PreAuthorize("@ss.hasPermission('inventario:acesso-remoto:update')")
    public CommonResult<PlanilhaVOs.Previa> analisar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(planilhaAcessoRemoto.analisar(entrada));
        }
    }

    @PostMapping("/perfil/importar")
    @Operation(summary = "Aplicar a planilha de perfis; só desliga os ausentes indicados em removerIds")
    @PreAuthorize("@ss.hasPermission('inventario:acesso-remoto:update')")
    public CommonResult<PlanilhaVOs.Resultado> importar(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return success(planilhaAcessoRemoto.aplicar(entrada, ids, getLoginUserId()));
        }
    }

}
