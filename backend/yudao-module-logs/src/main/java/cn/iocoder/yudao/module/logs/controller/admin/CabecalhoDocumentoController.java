package cn.iocoder.yudao.module.logs.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.logs.service.CabecalhoRelatorioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * O cabeçalho dos documentos impressos (logo, órgão, setor e endereço) para qualquer pessoa com login: o servidor que
 * imprime o próprio termo de responsabilidade também precisa dele. Só a leitura; editar continua com o Administrador,
 * em Logs → Histórico do navegador → Cabeçalho dos relatórios.
 */
@Tag(name = "CO-TI - Cabeçalho dos documentos")
@RestController
@RequestMapping("/logs/cabecalho-documento")
public class CabecalhoDocumentoController {

    @Resource
    private CabecalhoRelatorioService cabecalhoService;

    @GetMapping
    @Operation(summary = "Logo, órgão, setor e endereço para o topo dos documentos impressos")
    public CommonResult<CabecalhoRelatorioService.CabecalhoVO> obter() {
        return success(cabecalhoService.tela());
    }

}
