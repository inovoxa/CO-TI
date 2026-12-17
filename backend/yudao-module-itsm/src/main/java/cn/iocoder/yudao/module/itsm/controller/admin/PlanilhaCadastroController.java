package cn.iocoder.yudao.module.itsm.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.service.planilha.ImportacaoCadastro;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaCalendarios;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaCategorias;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaEquipes;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaFeriados;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaOcupacoes;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaOrigens;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaSistemas;
import cn.iocoder.yudao.module.itsm.service.planilha.PlanilhaSlas;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * Exportar e importar (com prévia) os cadastros do Service Desk. Além da permissão de cada cadastro, a API só aceita o
 * perfil Administrador nesses caminhos (PlanilhasSoAdministrador).
 */
@Tag(name = "CO-TI - Planilhas dos cadastros do Service Desk")
@RestController
@RequestMapping("/itsm")
@Validated
public class PlanilhaCadastroController {

    @Resource
    private PlanilhaCategorias planilhaCategorias;
    @Resource
    private PlanilhaEquipes planilhaEquipes;
    @Resource
    private PlanilhaOrigens planilhaOrigens;
    @Resource
    private PlanilhaSistemas planilhaSistemas;
    @Resource
    private PlanilhaOcupacoes planilhaOcupacoes;
    @Resource
    private PlanilhaSlas planilhaSlas;
    @Resource
    private PlanilhaCalendarios planilhaCalendarios;
    @Resource
    private PlanilhaFeriados planilhaFeriados;

    // -------- categorias --------

    @GetMapping("/categoria/exportar")
    @Operation(summary = "Planilha das categorias")
    @PreAuthorize("@ss.hasPermission('itsm:categoria:query')")
    public void exportarCategorias(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "categorias.xlsx", planilhaCategorias.planilha());
    }

    @PostMapping("/categoria/importar/analisar")
    @Operation(summary = "Prévia da planilha de categorias, sem gravar nada")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:categoria:create', 'itsm:categoria:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarCategorias(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaCategorias, arquivo));
    }

    @PostMapping("/categoria/importar")
    @Operation(summary = "Aplicar a planilha de categorias; só desativa as ausentes indicadas em removerIds")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:categoria:create', 'itsm:categoria:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarCategorias(@RequestParam("arquivo") MultipartFile arquivo,
                                                                  @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaCategorias, arquivo, ids));
    }

    // -------- equipes --------

    @GetMapping("/equipe/exportar")
    @Operation(summary = "Planilha das equipes técnicas e seus membros")
    @PreAuthorize("@ss.hasPermission('itsm:equipe:query')")
    public void exportarEquipes(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "equipes.xlsx", planilhaEquipes.planilha());
    }

    @PostMapping("/equipe/importar/analisar")
    @Operation(summary = "Prévia da planilha de equipes, sem gravar nada")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:equipe:create', 'itsm:equipe:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarEquipes(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaEquipes, arquivo));
    }

    @PostMapping("/equipe/importar")
    @Operation(summary = "Aplicar a planilha de equipes; só desativa as ausentes indicadas em removerIds")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:equipe:create', 'itsm:equipe:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarEquipes(@RequestParam("arquivo") MultipartFile arquivo,
                                                               @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaEquipes, arquivo, ids));
    }

    // -------- origens --------

    @GetMapping("/origem/exportar")
    @Operation(summary = "Planilha das origens")
    @PreAuthorize("@ss.hasPermission('itsm:origem:query')")
    public void exportarOrigens(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "origens.xlsx", planilhaOrigens.planilha());
    }

    @PostMapping("/origem/importar/analisar")
    @Operation(summary = "Prévia da planilha de origens, sem gravar nada")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:origem:create', 'itsm:origem:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarOrigens(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaOrigens, arquivo));
    }

    @PostMapping("/origem/importar")
    @Operation(summary = "Aplicar a planilha de origens; só desativa as ausentes indicadas em removerIds")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:origem:create', 'itsm:origem:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarOrigens(@RequestParam("arquivo") MultipartFile arquivo,
                                                               @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaOrigens, arquivo, ids));
    }

    // -------- sistemas --------

    @GetMapping("/sistema/exportar")
    @Operation(summary = "Planilha dos sistemas que os formulários oferecem")
    @PreAuthorize("@ss.hasPermission('itsm:sistema:query')")
    public void exportarSistemas(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "sistemas.xlsx", planilhaSistemas.planilha());
    }

    @PostMapping("/sistema/importar/analisar")
    @Operation(summary = "Prévia da planilha de sistemas, sem gravar nada")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:sistema:create', 'itsm:sistema:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarSistemas(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaSistemas, arquivo));
    }

    @PostMapping("/sistema/importar")
    @Operation(summary = "Aplicar a planilha de sistemas; só desativa os ausentes indicados em removerIds")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:sistema:create', 'itsm:sistema:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarSistemas(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaSistemas, arquivo, ids));
    }

    // -------- ocupações (CBO) --------

    @GetMapping("/ocupacao/exportar")
    @Operation(summary = "Planilha das ocupações (CBO)")
    @PreAuthorize("@ss.hasPermission('itsm:ocupacao:query')")
    public void exportarOcupacoes(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "ocupacoes.xlsx", planilhaOcupacoes.planilha());
    }

    @PostMapping("/ocupacao/importar/analisar")
    @Operation(summary = "Prévia da planilha de ocupações, sem gravar nada")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:ocupacao:create', 'itsm:ocupacao:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarOcupacoes(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaOcupacoes, arquivo));
    }

    @PostMapping("/ocupacao/importar")
    @Operation(summary = "Aplicar a planilha de ocupações; só desativa as ausentes indicadas em removerIds")
    @PreAuthorize("@ss.hasAnyPermissions('itsm:ocupacao:create', 'itsm:ocupacao:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarOcupacoes(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaOcupacoes, arquivo, ids));
    }

    // -------- SLAs --------

    @GetMapping("/sla/exportar")
    @Operation(summary = "Planilha dos SLAs")
    @PreAuthorize("@ss.hasPermission('itsm:sla:query')")
    public void exportarSlas(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "slas.xlsx", planilhaSlas.planilha());
    }

    @PostMapping("/sla/importar/analisar")
    @Operation(summary = "Prévia da planilha de SLAs, sem gravar nada")
    @PreAuthorize("@ss.hasPermission('itsm:sla:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarSlas(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaSlas, arquivo));
    }

    @PostMapping("/sla/importar")
    @Operation(summary = "Aplicar a planilha de SLAs; só retira os ausentes indicados em removerIds")
    @PreAuthorize("@ss.hasPermission('itsm:sla:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarSlas(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaSlas, arquivo, ids));
    }

    // -------- calendários --------

    @GetMapping("/calendario/exportar")
    @Operation(summary = "Planilha dos calendários")
    @PreAuthorize("@ss.hasPermission('itsm:calendario:query')")
    public void exportarCalendarios(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "calendarios.xlsx", planilhaCalendarios.planilha());
    }

    @PostMapping("/calendario/importar/analisar")
    @Operation(summary = "Prévia da planilha de calendários, sem gravar nada")
    @PreAuthorize("@ss.hasPermission('itsm:calendario:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarCalendarios(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaCalendarios, arquivo));
    }

    @PostMapping("/calendario/importar")
    @Operation(summary = "Aplicar a planilha de calendários; só retira os ausentes indicados em removerIds")
    @PreAuthorize("@ss.hasPermission('itsm:calendario:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarCalendarios(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaCalendarios, arquivo, ids));
    }

    // -------- feriados --------

    @GetMapping("/feriado/exportar")
    @Operation(summary = "Planilha dos feriados")
    @PreAuthorize("@ss.hasPermission('itsm:calendario:query')")
    public void exportarFeriados(HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "feriados.xlsx", planilhaFeriados.planilha());
    }

    @PostMapping("/feriado/importar/analisar")
    @Operation(summary = "Prévia da planilha de feriados, sem gravar nada")
    @PreAuthorize("@ss.hasPermission('itsm:calendario:update')")
    public CommonResult<PlanilhaVOs.Previa> analisarFeriados(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return success(analisar(planilhaFeriados, arquivo));
    }

    @PostMapping("/feriado/importar")
    @Operation(summary = "Aplicar a planilha de feriados; só retira os ausentes indicados em removerIds")
    @PreAuthorize("@ss.hasPermission('itsm:calendario:update')")
    public CommonResult<PlanilhaVOs.Resultado> importarFeriados(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "removerIds", required = false) List<Long> ids) throws IOException {
        return success(aplicar(planilhaFeriados, arquivo, ids));
    }

    // ----------------------------------------------------------------

    private static PlanilhaVOs.Previa analisar(ImportacaoCadastro<?, ?> cadastro, MultipartFile arquivo) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return cadastro.analisar(entrada);
        }
    }

    private static PlanilhaVOs.Resultado aplicar(ImportacaoCadastro<?, ?> cadastro, MultipartFile arquivo, List<Long> ids) throws IOException {
        try (InputStream entrada = arquivo.getInputStream()) {
            return cadastro.aplicar(entrada, ids, getLoginUserId());
        }
    }

}
