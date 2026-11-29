package cn.iocoder.yudao.module.logs.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.logs.service.CabecalhoRelatorioService;
import cn.iocoder.yudao.module.logs.service.HistoricoNavegadorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * Logs → Histórico do navegador. O arquivo History vem em cada chamada e não fica guardado: a tela o envia de novo para
 * exportar ou gerar o PDF. Abrir, exportar e gerar vão para a auditoria.
 */
@Tag(name = "CO-TI - Logs: histórico do navegador")
@RestController
@RequestMapping("/logs/historico-navegador")
@Validated
public class HistoricoNavegadorController {

    private static final String VER = "@ss.hasPermission('logs:navegacao')";
    private static final String ADMINISTRADOR = "@ss.hasRole('super_admin')";

    @Resource
    private HistoricoNavegadorService service;
    @Resource
    private CabecalhoRelatorioService cabecalhoService;

    @PostMapping("/abrir")
    @Operation(summary = "Lê o arquivo History e devolve as visitas classificadas, da mais recente para a mais antiga")
    @PreAuthorize(VER)
    public CommonResult<HistoricoNavegadorService.Abertura> abrir(@RequestParam("arquivo") MultipartFile arquivo,
                                                                 @RequestParam("usuarioId") Long usuarioId,
                                                                 @RequestParam(value = "estacao", required = false) String estacao,
                                                                 @RequestParam(value = "perfil", required = false) String perfil,
                                                                 @RequestParam(value = "institucionais", required = false) String institucionais) throws IOException {
        try (InputStream in = arquivo.getInputStream()) {
            return success(service.abrir(in, arquivo.getOriginalFilename(), contexto(usuarioId, estacao, perfil, institucionais), getLoginUserId()));
        }
    }

    /** Só o perfil Administrador (regra das planilhas) */
    @PostMapping("/exportar")
    @Operation(summary = "Planilha das visitas do dia ou período e dos sites")
    @PreAuthorize(VER)
    public void exportar(@RequestParam("arquivo") MultipartFile arquivo,
                         @RequestParam("usuarioId") Long usuarioId,
                         @RequestParam(value = "estacao", required = false) String estacao,
                         @RequestParam(value = "perfil", required = false) String perfil,
                         @RequestParam(value = "institucionais", required = false) String institucionais,
                         @RequestParam(value = "de", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                         @RequestParam(value = "ate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                         @RequestParam(value = "texto", required = false) String texto,
                         HttpServletResponse resposta) throws IOException {
        List<Planilha.Aba> abas;
        try (InputStream in = arquivo.getInputStream()) {
            abas = service.planilha(in, arquivo.getOriginalFilename(), contexto(usuarioId, estacao, perfil, institucionais),
                    de, ate, texto, getLoginUserId());
        }
        Planilha.responder(resposta, "historico-navegador.xlsx", abas);
    }

    @PostMapping("/relatorio")
    @Operation(summary = "Relatório Executivo de Acessos em PDF")
    @PreAuthorize(VER)
    public void relatorio(@RequestParam("arquivo") MultipartFile arquivo,
                          @RequestParam("usuarioId") Long usuarioId,
                          @RequestParam(value = "estacao", required = false) String estacao,
                          @RequestParam(value = "perfil", required = false) String perfil,
                          @RequestParam(value = "institucionais", required = false) String institucionais,
                          @RequestParam(value = "de", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                          @RequestParam(value = "ate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                          @RequestParam(value = "detalhamento", defaultValue = "false") boolean detalhamento,
                          HttpServletResponse resposta) throws IOException {
        HistoricoNavegadorService.Pedido pedido = new HistoricoNavegadorService.Pedido(usuarioId, estacao, perfil, de, ate,
                lista(institucionais), detalhamento);
        HistoricoNavegadorService.Relatorio r;
        try (InputStream in = arquivo.getInputStream()) {
            r = service.gerar(in, arquivo.getOriginalFilename(), pedido, getLoginUserId());
        }
        Pdf.responder(resposta, r.arquivo(), r.pdf());
    }

    // ---------------------------------------------------------------- cabeçalho dos relatórios

    @GetMapping("/cabecalho")
    @Operation(summary = "Cabeçalho dos relatórios em PDF (órgão, setor, endereço e logo)")
    @PreAuthorize(VER)
    public CommonResult<CabecalhoRelatorioService.CabecalhoVO> cabecalho() {
        return success(cabecalhoService.tela());
    }

    @Data
    public static class CabecalhoReq {
        private String orgao;
        private String setor;
        private String endereco;
    }

    @PutMapping("/cabecalho")
    @Operation(summary = "Salvar nome do órgão, setor e endereço do cabeçalho")
    @PreAuthorize(ADMINISTRADOR)
    public CommonResult<Boolean> salvarCabecalho(@RequestBody CabecalhoReq req) {
        cabecalhoService.salvarTextos(req.getOrgao(), req.getSetor(), req.getEndereco());
        return success(true);
    }

    @PostMapping("/cabecalho/logo")
    @Operation(summary = "Trocar o logo do cabeçalho (PNG ou JPEG, até 900 KB)")
    @PreAuthorize(ADMINISTRADOR)
    public CommonResult<Boolean> salvarLogo(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        cabecalhoService.salvarLogo(arquivo.getBytes());
        return success(true);
    }

    @DeleteMapping("/cabecalho/logo")
    @Operation(summary = "Tirar o logo do cabeçalho")
    @PreAuthorize(ADMINISTRADOR)
    public CommonResult<Boolean> tirarLogo() {
        cabecalhoService.salvarLogo(null);
        return success(true);
    }

    // ----------------------------------------------------------------

    private static HistoricoNavegadorService.Contexto contexto(Long usuarioId, String estacao, String perfil, String institucionais) {
        return new HistoricoNavegadorService.Contexto(usuarioId, estacao, perfil, lista(institucionais));
    }

    private static List<String> lista(String institucionais) {
        return institucionais == null ? List.of() : List.of(institucionais.split("[,;\\s]+"));
    }

}
