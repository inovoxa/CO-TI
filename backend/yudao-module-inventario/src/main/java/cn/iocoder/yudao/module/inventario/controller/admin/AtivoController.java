package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.service.AlertaInventarioService;
import cn.iocoder.yudao.module.inventario.service.AtivoService;
import cn.iocoder.yudao.module.inventario.service.LicencaInventarioService;
import cn.iocoder.yudao.module.inventario.service.MovimentacaoInventarioService;
import cn.iocoder.yudao.module.inventario.service.PainelUnidadeService;
import cn.iocoder.yudao.module.inventario.service.RenovacaoInventarioService;
import cn.iocoder.yudao.module.inventario.service.PainelInventarioService;
import cn.iocoder.yudao.module.inventario.service.RelatorioInventarioService;
import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CTI - Inventário: ativos")
@RestController
@RequestMapping("/inventario/ativo")
@Validated
public class AtivoController {

    @Resource
    private AtivoService ativoService;
    @Resource
    private cn.iocoder.yudao.module.inventario.service.SwitchPortaService switchPortaService;
    @Resource
    private cn.iocoder.yudao.module.inventario.service.ImpactoService impactoService;
    @Resource
    private AlertaInventarioService alertaInventarioService;
    @Resource
    private LicencaInventarioService licencaInventarioService;
    @Resource
    private RelatorioInventarioService relatorioInventarioService;
    @Resource
    private PainelInventarioService painelInventarioService;
    @Resource
    private cn.iocoder.yudao.module.inventario.service.ConsistenciaInventarioService consistenciaService;
    @Resource
    private MovimentacaoInventarioService movimentacaoInventarioService;
    @Resource
    private RenovacaoInventarioService renovacaoInventarioService;
    @Resource
    private PainelUnidadeService painelUnidadeService;
    @Resource
    private cn.iocoder.yudao.module.inventario.service.AcessoRemotoService acessoRemotoService;
    @Resource
    private cn.iocoder.yudao.module.inventario.service.RelatorioMensalUnidadeService relatorioMensalUnidadeService;

    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @GetMapping("/unidades")
    @Operation(summary = "Unidades de Monitoramento → Unidades e endereços (filtro e cadastro do ativo)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<List<Map<String, Object>>> unidades() {
        return success(jdbcTemplate.queryForList("""
                SELECT u.id, u.name AS nome, u.dept_id AS "deptId", u.status = 0 AS ativa
                FROM monitor_unit u JOIN system_dept d ON d.id = u.dept_id AND d.deleted = 0
                WHERE u.deleted = 0 ORDER BY u.name
                """));
    }

    @GetMapping("/computadores-por-unidade")
    @Operation(summary = "Computadores (desktop e notebook) em uso por unidade, com os subsetores: departamento da unidade → quantidade")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<Map<Long, Long>> computadoresPorUnidade() {
        return success(ativoService.computadoresPorUnidade());
    }

    @GetMapping("/movimentacoes")
    @Operation(summary = "Trocas de unidade dos ativos no período (agente, faixas ou à mão)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<MovimentacaoInventarioService.Resultado> movimentacoes(@RequestParam(defaultValue = "30") int dias,
                                                                              @RequestParam(required = false) String unidade) {
        return success(movimentacaoInventarioService.listar(dias, unidade));
    }

    @GetMapping("/movimentacoes/exportar")
    @Operation(summary = "Movimentações entre unidades em planilha")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportarMovimentacoes(@RequestParam(defaultValue = "30") int dias, @RequestParam(required = false) String unidade,
                                      HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "movimentacoes.xlsx", movimentacaoInventarioService.exportar(dias, unidade, getLoginUserId()));
    }

    @GetMapping("/renovacao")
    @Operation(summary = "Plano de renovação: computadores a substituir ou melhorar, por unidade")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<RenovacaoInventarioService.Resultado> renovacao(@RequestParam(required = false) Long deptId) {
        return success(renovacaoInventarioService.planejar(deptId));
    }

    @GetMapping("/renovacao/exportar")
    @Operation(summary = "Plano de renovação em planilha (por unidade e máquinas)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportarRenovacao(@RequestParam(required = false) Long deptId, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "renovacao.xlsx", renovacaoInventarioService.exportar(deptId, getLoginUserId()));
    }

    @GetMapping("/painel-unidade")
    @Operation(summary = "Painel de uma unidade: equipamentos, discos, problemas, alertas, chamados, faixas e renovação")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PainelUnidadeService.Painel> painelUnidade(@RequestParam Long deptId) {
        return success(painelUnidadeService.painel(deptId));
    }

    @PostMapping("/relatorio-mensal/testar")
    @Operation(summary = "Manda para quem pediu o relatório mensal de uma unidade (o mês anterior), para conferir o e-mail")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<Integer> testarRelatorioMensal(@RequestParam Long deptId) {
        return success(relatorioMensalUnidadeService.testar(deptId, getLoginUserId()));
    }

    @PostMapping("/acesso-remoto")
    @Operation(summary = "Pede acesso remoto: devolve o IP e, com perfil, o ticket de uso único para o lançador (fica na auditoria e no histórico)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<cn.iocoder.yudao.module.inventario.controller.admin.vo.AcessoRemotoVOs.Pedido> acessoRemoto(
            @RequestParam("id") Long id, @RequestParam(value = "perfilId", required = false) Long perfilId) {
        return success(acessoRemotoService.registrar(id, perfilId, getLoginUserId()));
    }

    @GetMapping("/inconsistencias")
    @Operation(summary = "Unidade e usuário que não batem com as regras (faixa do IP; login do agente)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<cn.iocoder.yudao.module.inventario.service.ConsistenciaInventarioService.Resultado> inconsistencias(
            @RequestParam(value = "tipo", required = false) String tipo) {
        return success(consistenciaService.verificar(tipo));
    }

    @PostMapping("/inconsistencias/corrigir")
    @Operation(summary = "Corrigir unidade e/ou usuário pelas regras (fica no histórico de cada ativo)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Map<String, Integer>> corrigir(@RequestParam(value = "tipos", required = false) List<String> tipos,
                                                       @RequestParam(value = "tipo", required = false) String tipo) {
        return success(consistenciaService.corrigir(tipos, tipo, getLoginUserId()));
    }

    @GetMapping("/page")
    @Operation(summary = "Lista de ativos (filtros e alertas)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PageResult<AtivoVOs.Resp>> pagina(@Valid AtivoVOs.PaginaReq req) {
        return success(ativoService.pagina(req));
    }

    @GetMapping("/exportar-excel")
    @Operation(summary = "Lista de ativos em planilha, com os filtros da tela")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:exportar')")
    public void exportarExcel(@Valid AtivoVOs.PaginaReq req, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "inventario.xlsx", relatorioInventarioService.ativos(req, getLoginUserId()));
    }

    // "relatorio" e não "exportar": exportar e importar planilhas é só do Administrador (PlanilhasSoAdministrador); o
    // relatório em PDF é de quem vê os ativos
    @GetMapping("/relatorio-pdf")
    @Operation(summary = "Relatório de equipamentos em PDF (por unidade), com os filtros da tela e espaço para a conferência")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportarPdf(@Valid AtivoVOs.PaginaReq req, HttpServletResponse resposta) throws IOException {
        Pdf.responder(resposta, "equipamentos.pdf", relatorioInventarioService.pdfEquipamentos(req, getLoginUserId()));
    }

    @GetMapping("/opcoes")
    @Operation(summary = "Sistemas, fabricantes e modelos existentes (para os filtros)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<AtivoVOs.Opcoes> opcoes() {
        return success(ativoService.opcoes());
    }

    @GetMapping("/contagens")
    @Operation(summary = "Totais e alertas (sem suporte, antivírus, sem contato)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<Map<String, Long>> contagens(@RequestParam(value = "semTelefones", required = false) Boolean semTelefones) {
        return success(ativoService.contagens(Boolean.TRUE.equals(semTelefones)));
    }

    @GetMapping("/get")
    @Operation(summary = "Ativo com componentes, softwares e chamados")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<AtivoVOs.Detalhe> detalhe(@RequestParam("id") Long id) {
        AtivoVOs.Detalhe d = ativoService.detalhe(id);
        d.setAlertas(alertaInventarioService.doAtivo(id));
        return success(d);
    }

    @GetMapping("/conexao")
    @Operation(summary = "Em que porta de switch o ativo está e, se for switch, o que está em cada porta (SNMP)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<AtivoVOs.Conexao> conexao(@RequestParam("id") Long id) {
        return success(switchPortaService.conexao(id));
    }

    @GetMapping("/impacto")
    @Operation(summary = "Mapa de impacto: o que fica sem rede se o ativo parar e de quem ele depende (pelas portas dos switches)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<cn.iocoder.yudao.module.inventario.controller.admin.vo.ImpactoVOs.Impacto> impacto(@RequestParam("id") Long id) {
        return success(impactoService.impacto(id));
    }

    @GetMapping("/impacto/exportar")
    @Operation(summary = "Mapa de impacto em planilha: equipamentos, pessoas e sistemas afetados")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportarImpacto(@RequestParam("id") Long id, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "impacto.xlsx", impactoService.exportar(id, getLoginUserId()));
    }

    @GetMapping("/historico")
    @Operation(summary = "O que mudou no ativo")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PageResult<AtivoVOs.Historico>> historico(@RequestParam("id") Long id, @Valid PageParam pagina) {
        return success(ativoService.historico(id, pagina));
    }

    @GetMapping("/do-usuario")
    @Operation(summary = "Ativos de uma pessoa")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<List<AtivoVOs.Resp>> doUsuario(@RequestParam("usuarioId") Long usuarioId) {
        return success(ativoService.doUsuario(usuarioId));
    }

    @GetMapping("/dos-ips")
    @Operation(summary = "Ativos com estes IPs (de quem é um IP visto nos logs)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<List<AtivoVOs.Resp>> dosIps(@RequestParam("ips") List<String> ips) {
        return success(ativoService.dosIps(ips.stream().limit(100).toList()));
    }

    @PostMapping("/create")
    @Operation(summary = "Cadastrar ativo sem agente")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Long> criar(@Valid @RequestBody AtivoVOs.CriarReq req) {
        return success(ativoService.criar(req, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "Situação, patrimônio, unidade e observação (e os demais campos em ativo manual)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<Boolean> atualizar(@Valid @RequestBody AtivoVOs.AtualizarReq req) {
        ativoService.atualizar(req, getLoginUserId());
        return success(true);
    }

    @GetMapping("/software/page")
    @Operation(summary = "Catálogo de softwares com o número de instalações")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PageResult<AtivoVOs.SoftwareResp>> softwares(@RequestParam(value = "busca", required = false) String busca,
                                                                      @Valid PageParam pagina) {
        PageResult<AtivoVOs.SoftwareResp> p = ativoService.softwares(busca, pagina);
        Map<Long, List<String>> licencas = licencaInventarioService.licencasDosSoftwares(
                p.getList().stream().map(AtivoVOs.SoftwareResp::getId).toList());
        p.getList().forEach(s -> s.setLicencas(licencas.getOrDefault(s.getId(), List.of())));
        return success(p);
    }

    @GetMapping("/painel")
    @Operation(summary = "Painel do inventário: totais e distribuições do parque")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<PainelInventarioService.Painel> painel() {
        return success(painelInventarioService.painel());
    }

    @GetMapping("/agentes")
    @Operation(summary = "Como apontar os agentes e quem está reportando")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:update')")
    public CommonResult<AtivoVOs.PainelAgentes> agentes() {
        return success(ativoService.painel());
    }

    // ---------------------------------------------------------------- chamados

    @GetMapping("/do-chamado")
    @Operation(summary = "Ativos ligados a um chamado")
    @PreAuthorize("@ss.hasPermission('itsm:chamado:query')")
    public CommonResult<List<AtivoVOs.Resp>> doChamado(@RequestParam("chamadoId") Long chamadoId) {
        return success(ativoService.doChamado(chamadoId, getLoginUserId()));
    }

    @PostMapping("/vincular")
    @Operation(summary = "Ligar ativo a chamado")
    @PreAuthorize("@ss.hasPermission('itsm:chamado:update')")
    public CommonResult<Boolean> vincular(@Valid @RequestBody AtivoVOs.VinculoReq req) {
        ativoService.vincular(req, getLoginUserId());
        return success(true);
    }

    @PostMapping("/desvincular")
    @Operation(summary = "Desligar ativo do chamado")
    @PreAuthorize("@ss.hasPermission('itsm:chamado:update')")
    public CommonResult<Boolean> desvincular(@Valid @RequestBody AtivoVOs.VinculoReq req) {
        ativoService.desvincular(req, getLoginUserId());
        return success(true);
    }

}
