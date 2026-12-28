package cn.iocoder.yudao.module.inventario.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SnmpVOs;
import cn.iocoder.yudao.module.inventario.service.PaginasImpressoraService;
import cn.iocoder.yudao.module.inventario.service.SnmpService;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import jakarta.servlet.http.HttpServletResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CTI - Inventário: SNMP")
@RestController
@RequestMapping("/inventario/snmp")
@Validated
public class SnmpController {

    @Resource
    private SnmpService snmpService;
    @Resource
    private PaginasImpressoraService paginasImpressoraService;

    @GetMapping("/faixas")
    @Operation(summary = "Faixas extras que o servidor consulta direto (VLAN de gerência)")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<SnmpVOs.FaixasExtras> faixas() {
        return success(snmpService.faixas());
    }

    @PutMapping("/faixas")
    @Operation(summary = "Salvar as faixas extras (uma por linha, até /22 cada)")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<SnmpVOs.FaixasExtras> salvarFaixas(@Valid @RequestBody SnmpVOs.FaixasExtras req) {
        return success(snmpService.salvarFaixas(req.getFaixas(), getLoginUserId()));
    }

    @GetMapping("/paginas")
    @Operation(summary = "Páginas impressas por mês, por impressora (leituras do contador pelo SNMP)")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<SnmpVOs.Paginas> paginas(@Valid SnmpVOs.PaginasReq req) {
        return success(paginasImpressoraService.paginas(req));
    }

    @GetMapping("/paginas/exportar")
    @Operation(summary = "Planilha das páginas por mês (só Administrador)")
    @PreAuthorize("@ss.hasRole('super_admin')")
    public void exportarPaginas(@Valid SnmpVOs.PaginasReq req, HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "paginas-impressoras.xlsx", paginasImpressoraService.planilha(req));
    }

    @GetMapping("/credenciais")
    @Operation(summary = "Credenciais SNMP (sem os segredos)")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<List<SnmpVOs.Credencial>> credenciais() {
        return success(snmpService.credenciais());
    }

    @PostMapping("/credencial")
    @Operation(summary = "Criar ou alterar credencial (segredo vazio = mantém o guardado)")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<Long> salvar(@Valid @RequestBody SnmpVOs.Credencial req) {
        return success(snmpService.salvarCredencial(req));
    }

    @DeleteMapping("/credencial")
    @Operation(summary = "Excluir credencial")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<Boolean> excluir(@RequestParam("id") Long id) {
        snmpService.excluirCredencial(id);
        return success(true);
    }

    @GetMapping("/alvos")
    @Operation(summary = "IPs consultados e o resultado da última tentativa")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<List<SnmpVOs.Alvo>> alvos(@RequestParam(required = false) String situacao,
                                                  @RequestParam(required = false) String busca) {
        return success(snmpService.alvosConsultados(situacao, busca));
    }

    @GetMapping("/alvos/resumo")
    @Operation(summary = "Quantos IPs são consultados, quantos respondem e quantos estão mudos")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public CommonResult<SnmpVOs.ResumoAlvos> resumoAlvos() {
        return success(snmpService.resumoAlvos());
    }

    @GetMapping("/alvos/exportar")
    @Operation(summary = "Planilha dos IPs consultados, com o filtro da tela")
    @PreAuthorize("@ss.hasPermission('inventario:ativo:query')")
    public void exportarAlvos(@RequestParam(required = false) String situacao, @RequestParam(required = false) String busca,
                              HttpServletResponse resposta) throws IOException {
        Planilha.responder(resposta, "ips-snmp.xlsx", snmpService.planilhaAlvos(situacao, busca));
    }

    @PostMapping("/consultar")
    @Operation(summary = "Consultar um IP agora (grava o ativo se responder)")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<SnmpVOs.Resultado> consultar(@RequestParam("ip") String ip) {
        return success(snmpService.consultar(ip.strip()));
    }

    @PostMapping("/varrer")
    @Operation(summary = "Varrer todos os alvos agora")
    @PreAuthorize("@ss.hasPermission('inventario:snmp:update')")
    public CommonResult<SnmpVOs.Varredura> varrer() {
        return success(snmpService.varrer());
    }

}
