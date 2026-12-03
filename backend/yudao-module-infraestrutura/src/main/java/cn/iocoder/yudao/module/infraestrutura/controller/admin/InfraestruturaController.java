package cn.iocoder.yudao.module.infraestrutura.controller.admin;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.infraestrutura.controller.admin.vo.InfraVOs;
import cn.iocoder.yudao.module.infraestrutura.service.BackupService;
import cn.iocoder.yudao.module.infraestrutura.service.CapacidadeService;
import cn.iocoder.yudao.module.infraestrutura.service.RotinaRegistro;
import cn.iocoder.yudao.module.system.service.retencao.RetencaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "CO-TI - Infraestrutura")
@RestController
@RequestMapping("/infraestrutura")
@Validated
public class InfraestruturaController {

    private static final ErrorCode RETENCAO_INVALIDA = new ErrorCode(1_098_000_000, "{}");

    @Resource
    private CapacidadeService capacidadeService;
    @Resource
    private RetencaoService retencaoService;
    @Resource
    private RotinaRegistro rotinaRegistro;
    @Resource
    private BackupService backupService;
    @Resource
    private AuditoriaService auditoria;

    @GetMapping("/capacidade")
    @Operation(summary = "Espaço, crescimento e previsão")
    @PreAuthorize("@ss.hasPermission('infra:capacidade:query')")
    public CommonResult<InfraVOs.Capacidade> capacidade() {
        return success(capacidadeService.obter());
    }

    @Value("${CO_TI_VERSAO_SISTEMA:local}")
    private String versaoSistema;
    @Value("${CO_TI_COMMIT:}")
    private String commit;

    @GetMapping("/versao")
    @Operation(summary = "Versão do CO-TI instalada (tela inicial): a tag da imagem ou \"main\", e o commit")
    public CommonResult<Map<String, String>> versao() {
        // qualquer pessoa logada: sem dado sensível, ajuda a saber o que está instalado ao pedir suporte
        String v = versaoSistema == null || versaoSistema.isBlank() ? "local" : versaoSistema.replaceFirst("^v", "");
        String c = commit == null ? "" : commit.length() > 8 ? commit.substring(0, 8) : commit;
        return success(Map.of("versao", v, "commit", c));
    }

    @GetMapping("/backup")
    @Operation(summary = "Situação do backup: último bom, última falha e arquivos guardados")
    @PreAuthorize("@ss.hasPermission('infra:capacidade:query')")
    public CommonResult<InfraVOs.Backup> backup() {
        return success(backupService.situacao());
    }

    @GetMapping("/retencao")
    @Operation(summary = "Por quanto tempo cada dado fica guardado")
    @PreAuthorize("@ss.hasPermission('infra:capacidade:query')")
    public CommonResult<List<RetencaoService.Item>> retencao() {
        return success(retencaoService.listar());
    }

    @PutMapping("/retencao")
    @Operation(summary = "Altera um prazo de retenção ou limite")
    @PreAuthorize("@ss.hasPermission('infra:retencao:update')")
    public CommonResult<Boolean> salvarRetencao(@Valid @RequestBody InfraVOs.SalvarRetencao req) {
        Long userId = getLoginUserId();
        int anterior;
        try {
            anterior = retencaoService.salvar(req.getChave(), req.getValor(), String.valueOf(userId));
        } catch (IllegalArgumentException e) {
            throw exception(RETENCAO_INVALIDA, e.getMessage());
        }
        auditoria.registrar("infra.retencao_alterada", userId, null, Map.of("item", req.getChave(), "antes", anterior, "depois", req.getValor()));
        return success(true);
    }

    @GetMapping("/rotinas")
    @Operation(summary = "Última execução de cada rotina agendada")
    @PreAuthorize("@ss.hasPermission('infra:rotina:query')")
    public CommonResult<List<InfraVOs.Rotina>> rotinas() {
        return success(rotinaRegistro.listar());
    }

}
