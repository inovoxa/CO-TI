package cn.iocoder.yudao.module.itsm.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CatalogoVOs;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.itsm.service.AprovacaoService;
import cn.iocoder.yudao.module.itsm.service.CelularDoPerfil;
import cn.iocoder.yudao.module.itsm.service.FormularioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * Catálogo de serviços e "Minhas aprovações": qualquer usuário logado. O serviço confere quem é o aprovador.
 */
@Tag(name = "CO-TI - Catálogo de serviços e minhas aprovações")
@RestController
@RequestMapping("/itsm/portal")
@Validated
public class PortalCatalogoController {

    @Resource
    private FormularioService formularioService;
    @Resource
    private AprovacaoService aprovacaoService;
    @Resource
    private CelularDoPerfil celularDoPerfil;
    @Resource
    private CadastroService cadastroService;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/catalogo")
    @Operation(summary = "Formulários ativos, agrupados pelo campo grupo")
    public CommonResult<List<CatalogoVOs.FormularioCatalogo>> catalogo() {
        return success(formularioService.catalogo());
    }

    @PostMapping("/catalogo/enviar")
    @Operation(summary = "Enviar um formulário: abre o chamado e devolve o número")
    public CommonResult<Long> enviar(@Valid @RequestBody CatalogoVOs.EnviarReq req) {
        req.setExigirUnidade(true);
        req.setExigirTermo(true);
        Long id = formularioService.enviar(req, getLoginUserId());
        celularDoPerfil.preencherSeVazio(getLoginUserId(), req.getRespostas());
        return success(id);
    }

    @GetMapping("/sistemas")
    @Operation(summary = "Sistemas ativos, para as perguntas do tipo sistema")
    public CommonResult<List<CadastroVOs.SistemaOpcao>> sistemas() {
        return success(cadastroService.listarSistemas(true).stream()
                .map(s -> new CadastroVOs.SistemaOpcao(s.getNome(), s.getEscopo(), Boolean.TRUE.equals(s.getExigeDadosSaude()))).toList());
    }

    @GetMapping("/ocupacoes")
    @Operation(summary = "Ocupações (CBO) ativas, para as perguntas do tipo ocupacao")
    public CommonResult<List<CadastroVOs.OcupacaoOpcao>> ocupacoes() {
        return success(cadastroService.listarOcupacoes(true).stream()
                .map(o -> new CadastroVOs.OcupacaoOpcao(o.getNome(), o.getCodigo(), Boolean.TRUE.equals(o.getExigeMicroarea()))).toList());
    }

    /**
     * Quem pode aprovar, para a pergunta do tipo aprovador: nome, setor e o e-mail institucional, que é o que a pergunta
     * guarda. Só quem tem o papel Aprovador e e-mail cadastrado; os demais usuários continuam sem e-mail exposto.
     */
    @GetMapping("/aprovadores")
    @Operation(summary = "Buscar aprovadores por nome ou login (no máximo 30), com o e-mail")
    public CommonResult<List<CadastroVOs.AprovadorOpcao>> aprovadores(@RequestParam(value = "nome", required = false) String nome) {
        List<AdminUserDO> lista = aprovacaoService.buscarAprovadores(nome).stream()
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank()).toList();
        Map<Long, DeptRespDTO> setores = deptApi.getDeptMap(lista.stream().map(AdminUserDO::getDeptId).filter(Objects::nonNull).toList());
        return success(lista.stream().map(u -> new CadastroVOs.AprovadorOpcao(u.getNickname(), u.getEmail().trim().toLowerCase(java.util.Locale.ROOT),
                u.getDeptId() == null || setores.get(u.getDeptId()) == null ? null : setores.get(u.getDeptId()).getName())).toList());
    }

    @GetMapping("/meu-celular")
    @Operation(summary = "Celular do perfil (só os dígitos), para preencher o \"Celular para contato\" dos formulários")
    public CommonResult<String> meuCelular() {
        return success(celularDoPerfil.doPerfil(getLoginUserId()));
    }

    @PutMapping("/meu-celular")
    @Operation(summary = "Troca o celular do próprio perfil pelo digitado no formulário (a pessoa confirmou)")
    public CommonResult<Boolean> atualizarMeuCelular(@RequestParam("celular") String celular) {
        celularDoPerfil.atualizar(getLoginUserId(), celular);
        return success(true);
    }

    @GetMapping("/aprovacoes")
    @Operation(summary = "Pedidos de aprovação endereçados a mim")
    public CommonResult<List<CatalogoVOs.AprovacaoResp>> minhas(@RequestParam(value = "pendentes", defaultValue = "true") boolean pendentes) {
        return success(aprovacaoService.converter(aprovacaoService.minhas(getLoginUserId(), pendentes), true));
    }

    @PostMapping("/aprovacoes/responder")
    @Operation(summary = "Aprovar ou recusar")
    public CommonResult<Boolean> responder(@Valid @RequestBody CatalogoVOs.ResponderAprovacaoReq req) {
        aprovacaoService.responder(req.getId(), req.getAprovar(), req.getComentario(), getLoginUserId());
        return success(true);
    }

}
