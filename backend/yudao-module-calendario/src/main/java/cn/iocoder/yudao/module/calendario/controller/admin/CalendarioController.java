package cn.iocoder.yudao.module.calendario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.calendario.service.CalendarioService;
import cn.iocoder.yudao.module.calendario.service.RecadoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CTI - Calendário")
@RestController
@RequestMapping("/calendario")
@Validated
public class CalendarioController {

    private static final String USAR = "@ss.hasPermission('calendario:usar')";

    private static final String PUBLICAR = "@ss.hasPermission('calendario:recado')";

    @Resource
    private CalendarioService calendario;
    @Resource
    private RecadoService recados;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    /** Data de nascimento de quem está logado: fica em Meu perfil, que todo mundo acessa. */
    @GetMapping("/meu-nascimento")
    @Operation(summary = "Minha data de nascimento")
    public CommonResult<CalendarioService.Nascimento> meuNascimento() {
        return success(calendario.meuNascimento(getLoginUserId()));
    }

    @PutMapping("/meu-nascimento")
    @Operation(summary = "Salva minha data de nascimento e se ela aparece no calendário")
    public CommonResult<Boolean> salvarNascimento(@RequestBody CalendarioService.NascimentoReq req) {
        calendario.salvarNascimento(getLoginUserId(), req);
        return success(true);
    }

    @GetMapping("/unidades")
    @Operation(summary = "Unidades de Unidades e endereços, para o filtro e o recado")
    @PreAuthorize(USAR)
    public CommonResult<List<CalendarioService.Unidade>> unidades() {
        return success(calendario.unidades());
    }

    @GetMapping("/aniversariantes")
    @Operation(summary = "Aniversariantes do ano ou do mês, de uma unidade e das que ficam abaixo dela")
    @PreAuthorize(USAR)
    public CommonResult<List<CalendarioService.Aniversariante>> aniversariantes(
            @RequestParam("ano") int ano, @RequestParam(value = "mes", required = false) Integer mes,
            @RequestParam(value = "deptId", required = false) Long deptId) {
        return success(calendario.aniversariantes(ano, mes, deptId, getLoginUserId()));
    }

    @GetMapping("/aniversariantes/exportar")
    @Operation(summary = "Planilha dos aniversariantes (dia e mês)")
    @PreAuthorize(USAR)
    public void exportarAniversariantes(@RequestParam("ano") int ano, @RequestParam(value = "mes", required = false) Integer mes,
                                        @RequestParam(value = "deptId", required = false) Long deptId,
                                        HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "aniversariantes.xlsx", calendario.exportarAniversariantes(ano, mes, deptId, getLoginUserId()));
    }

    @GetMapping("/eventos")
    @Operation(summary = "Meus compromissos no período")
    @PreAuthorize(USAR)
    public CommonResult<List<CalendarioService.Evento>> eventos(
            @RequestParam("de") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam("ate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return success(calendario.eventos(getLoginUserId(), de, ate));
    }

    @GetMapping("/eventos/{id}")
    @Operation(summary = "Um compromisso meu ou para o qual fui convidado")
    @PreAuthorize(USAR)
    public CommonResult<CalendarioService.Evento> evento(@PathVariable("id") Long id) {
        return success(calendario.evento(getLoginUserId(), id));
    }

    @GetMapping("/pessoas")
    @Operation(summary = "Pessoas para convidar")
    @PreAuthorize(USAR)
    public CommonResult<List<CalendarioService.Pessoa>> pessoas(@RequestParam(value = "busca", required = false) String busca) {
        return success(calendario.pessoas(busca, getLoginUserId()));
    }

    public record RespostaReq(@NotBlank String resposta) {
    }

    @PostMapping("/eventos/{id}/resposta")
    @Operation(summary = "Respondo a um convite: sim, nao ou talvez")
    @PreAuthorize(USAR)
    public CommonResult<Boolean> responder(@PathVariable("id") Long id, @Valid @RequestBody RespostaReq req) {
        calendario.responder(getLoginUserId(), id, req.resposta());
        return success(true);
    }

    @PostMapping("/eventos/{id}/sair")
    @Operation(summary = "Saio de um compromisso para o qual fui convidado")
    @PreAuthorize(USAR)
    public CommonResult<Boolean> sair(@PathVariable("id") Long id) {
        calendario.sair(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/eventos")
    @Operation(summary = "Novo compromisso na minha agenda")
    @PreAuthorize(USAR)
    public CommonResult<Long> criar(@Valid @RequestBody CalendarioService.EventoReq req) {
        return success(calendario.criar(getLoginUserId(), req));
    }

    @PutMapping("/eventos/{id}")
    @Operation(summary = "Altera um compromisso meu")
    @PreAuthorize(USAR)
    public CommonResult<Boolean> alterar(@PathVariable("id") Long id, @Valid @RequestBody CalendarioService.EventoReq req) {
        calendario.alterar(getLoginUserId(), id, req);
        return success(true);
    }

    @DeleteMapping("/eventos/{id}")
    @Operation(summary = "Exclui um compromisso meu")
    @PreAuthorize(USAR)
    public CommonResult<Boolean> excluir(@PathVariable("id") Long id) {
        calendario.excluir(getLoginUserId(), id);
        return success(true);
    }

    // ---------- recados ----------

    @GetMapping("/recados")
    @Operation(summary = "Recados do período que enxergo (quem publica vê todos)")
    @PreAuthorize(USAR)
    public CommonResult<List<RecadoService.Recado>> recados(
            @RequestParam("de") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam("ate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return success(recados.recados(getLoginUserId(), securityFrameworkService.hasPermission("calendario:recado"), de, ate));
    }

    @GetMapping("/recados/pendentes")
    @Operation(summary = "Recados de hoje para o aviso de entrada (os que ainda não dei Ciente)")
    @PreAuthorize(USAR)
    public CommonResult<List<RecadoService.Recado>> recadosPendentes() {
        return success(recados.pendentes(getLoginUserId(), LocalDate.now()));
    }

    public record CienteReq(@NotNull @Size(max = 100) List<Long> ids) {
    }

    @GetMapping("/recados/tela-de-login")
    @Operation(summary = "Recados gerais de hoje marcados para a tela de login (público: aparece antes de entrar)")
    @PermitAll
    @TenantIgnore
    public CommonResult<List<RecadoService.RecadoPublico>> recadosTelaDeLogin() {
        return success(recados.naTelaDeLogin(LocalDate.now()));
    }

    @PostMapping("/recados/ciente")
    @Operation(summary = "Dou Ciente: o aviso de entrada não mostra mais estes recados")
    @PreAuthorize(USAR)
    public CommonResult<Boolean> recadosCiente(@Valid @RequestBody CienteReq req) {
        recados.ciente(getLoginUserId(), req.ids());
        return success(true);
    }

    @PostMapping("/recados")
    @Operation(summary = "Publica um recado")
    @PreAuthorize(PUBLICAR)
    public CommonResult<Long> criarRecado(@Valid @RequestBody RecadoService.RecadoReq req) {
        return success(recados.criar(getLoginUserId(), req));
    }

    @PutMapping("/recados/{id}")
    @Operation(summary = "Altera um recado")
    @PreAuthorize(PUBLICAR)
    public CommonResult<Boolean> alterarRecado(@PathVariable("id") Long id, @Valid @RequestBody RecadoService.RecadoReq req) {
        recados.alterar(id, req);
        return success(true);
    }

    @DeleteMapping("/recados/{id}")
    @Operation(summary = "Exclui um recado")
    @PreAuthorize(PUBLICAR)
    public CommonResult<Boolean> excluirRecado(@PathVariable("id") Long id) {
        recados.excluir(id);
        return success(true);
    }

}
