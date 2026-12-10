package cn.iocoder.yudao.module.itsm.controller.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CatalogoVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ChamadoVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SlaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SurtoVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.CategoriaDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.InteracaoDO;
import cn.iocoder.yudao.module.itsm.service.AprovacaoService;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import cn.iocoder.yudao.module.itsm.service.ChamadoService;
import cn.iocoder.yudao.module.itsm.service.SurtoService;
import cn.iocoder.yudao.module.system.service.monitor.UnidadeDoSetorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * Autoatendimento: qualquer usuário logado abre e acompanha os próprios chamados.
 * Não há permissão de menu aqui de propósito; o serviço confere a participação em cada chamado.
 */
@Tag(name = "CO-TI - Meus chamados (autoatendimento)")
@RestController
@RequestMapping("/itsm/portal")
@Validated
public class PortalChamadoController {

    @Resource
    private ChamadoService chamadoService;
    @Resource
    private CadastroService cadastroService;
    @Resource
    private AprovacaoService aprovacaoService;
    @Resource
    private SurtoService surtoService;
    @Resource
    private UnidadeDoSetorService unidadeDoSetorService;

    @Data
    public static class Unidades {
        /** Unidades e endereços (id da unidade) */
        private List<Unidade> lista;
        /** A do último chamado de quem pergunta (para vir já escolhida) */
        private Long minha;
    }

    public record Unidade(Long id, String nome) {
    }

    @GetMapping("/unidades")
    @Operation(summary = "Unidades para escolher na abertura do chamado, com a sugerida para quem abre")
    public CommonResult<Unidades> unidades() {
        Unidades u = new Unidades();
        u.setLista(unidadeDoSetorService.porId().entrySet().stream()
                .map(e -> new Unidade(e.getKey(), e.getValue()))
                .sorted(java.util.Comparator.comparing(Unidade::nome, String.CASE_INSENSITIVE_ORDER)).toList());
        u.setMinha(chamadoService.unidadeDaPessoa(getLoginUserId()));
        return success(u);
    }

    @Data
    public static class CategoriaPortal {
        private Long id;
        private Long parentId;
        private String nome;
        private String nomeCompleto;
        private String descricao;
        private Boolean paraIncidente;
        private Boolean paraRequisicao;
    }

    @GetMapping("/categorias")
    @Operation(summary = "Categorias visíveis no portal")
    public CommonResult<List<CategoriaPortal>> categorias() {
        return success(cadastroService.listarCategorias(true, true).stream().map(c -> {
            CategoriaPortal p = new CategoriaPortal();
            p.setId(c.getId());
            p.setParentId(c.getParentId());
            p.setNome(c.getNome());
            p.setNomeCompleto(c.getNomeCompleto());
            p.setDescricao(c.getDescricao());
            p.setParaIncidente(c.getParaIncidente());
            p.setParaRequisicao(c.getParaRequisicao());
            return p;
        }).toList());
    }

    @PostMapping("/abrir")
    @Operation(summary = "Abrir chamado em meu nome")
    public CommonResult<Long> abrir(@Valid @RequestBody ChamadoVOs.AbrirReq req) {
        req.setExigirUnidade(true);
        return success(chamadoService.abrirPortal(req, getLoginUserId()));
    }

    @GetMapping("/problemas-da-unidade")
    @Operation(summary = "Problemas já em atendimento na minha unidade")
    public CommonResult<List<SurtoVOs.ProblemaDaUnidade>> problemasDaUnidade() {
        return success(surtoService.problemasDaUnidade(getLoginUserId()));
    }

    @PostMapping("/juntar-problema")
    @Operation(summary = "É o meu caso: abre meu chamado já ligado ao problema")
    public CommonResult<Long> juntarProblema(@Valid @RequestBody SurtoVOs.JuntarReq req) {
        return success(surtoService.juntar(req.getProblemaId(), getLoginUserId()));
    }

    @GetMapping("/meus")
    @Operation(summary = "Chamados em que sou solicitante ou observador")
    public CommonResult<PageResult<ChamadoVOs.Resp>> meus(@Valid PageParam pagina,
                                                         @RequestParam(value = "somenteAbertos", defaultValue = "false") boolean somenteAbertos) {
        return success(chamadoService.meus(pagina, getLoginUserId(), somenteAbertos));
    }

    @GetMapping("/get")
    @Operation(summary = "Detalhe de um chamado meu")
    public CommonResult<ChamadoVOs.Resp> obter(@RequestParam("id") Long id) {
        return success(chamadoService.obterComoParticipante(id, getLoginUserId()));
    }

    @GetMapping("/linha-do-tempo")
    @Operation(summary = "Linha do tempo (sem itens privados)")
    public CommonResult<List<ChamadoVOs.Interacao>> linhaDoTempo(@RequestParam("id") Long id) {
        return success(chamadoService.linhaDoTempo(id, getLoginUserId()));
    }

    @PostMapping("/acompanhamento")
    @Operation(summary = "Escrever no chamado (num solucionado, recusa a solução e reabre)")
    public CommonResult<Long> acompanhamento(@Valid @RequestBody ChamadoVOs.InteracaoReq req) {
        req.setTipo(InteracaoDO.ACOMPANHAMENTO);
        req.setPrivado(false);
        return success(chamadoService.adicionarInteracao(req, getLoginUserId(), false));
    }

    @PostMapping("/avaliar-solucao")
    @Operation(summary = "Aprovar (fecha) ou recusar (reabre) a solução")
    public CommonResult<Boolean> avaliarSolucao(@Valid @RequestBody ChamadoVOs.AvaliarSolucaoReq req) {
        chamadoService.avaliarSolucao(req, getLoginUserId());
        return success(true);
    }

    @PostMapping("/satisfacao")
    @Operation(summary = "Responder a pesquisa de satisfação (nota de 1 a 5)")
    public CommonResult<Boolean> satisfacao(@Valid @RequestBody SlaVOs.SatisfacaoReq req) {
        chamadoService.responderPesquisa(req.getChamadoId(), req.getNota(), req.getComentario(), getLoginUserId());
        return success(true);
    }

    // -------- aprovações e senha provisória --------

    @GetMapping("/aprovacoes-do-chamado")
    @Operation(summary = "Aprovações de um chamado meu")
    public CommonResult<List<CatalogoVOs.AprovacaoResp>> aprovacoesDoChamado(@RequestParam("id") Long id) {
        return success(aprovacaoService.converter(chamadoService.aprovacoes(id, getLoginUserId()), false));
    }

    @PostMapping("/revelar-senha")
    @Operation(summary = "Ver a senha provisória da operação no AD (uma única vez; depois ela é apagada)")
    public CommonResult<String> revelarSenha(@RequestParam("id") Long id) {
        return success(chamadoService.revelarSenha(id, getLoginUserId()));
    }

}
