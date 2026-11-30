package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.seguranca.CifradorSegredos;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAd;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSimulado;
import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSsh;
import cn.iocoder.yudao.module.itsm.config.ItsmProperties;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ExecucaoAdDO;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CatalogoVOs;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ExecucaoAdMapper;
import cn.iocoder.yudao.module.itsm.service.email.EnvioEmailService;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.*;

/**
 * Operações no AD pedidas por formulário: fila, execução, resultado no chamado e a senha provisória.
 *
 * <p>Ciclo: aguardando_aprovacao → (aprovado) pronta → executando → sucesso | erro; recusada; cancelada.
 * Pedido de integração: aguardando_confirmacao → (um técnico confirma) pronta, ou direto pronta, podendo ter data futura.
 * Falha de infraestrutura (rede/SSH) volta para "pronta" com nova tentativa em 1, 5 e 15 minutos.
 * Resposta {sucesso:false} do script (ex.: usuário não existe) vira "erro" direto: repetir não adianta.
 *
 * <p>A senha provisória nunca vai para a linha do tempo nem para o log: fica cifrada (chave-mestra) e o
 * solicitante a recebe uma única vez, no portal ou no canal de atendimento ("SENHA"); depois disso é apagada.
 */
@Slf4j
@Service
public class ExecucaoAdService {

    public static final Set<String> ACOES_COM_SENHA = Set.of("Criar", "Reset", "Reativar", "Transferir");
    private static final int[] ESPERA_MIN = {1, 5, 15};

    @Resource
    private ExecucaoAdMapper execucaoMapper;
    @Resource
    private ChamadoMapper chamadoMapper;
    @Resource
    private ItsmProperties props;
    @Resource
    private CifradorSegredos cifrador;
    @Resource
    private AuditoriaService auditoria;
    @Resource
    private SinoChamadoService sino;
    @Resource
    @Lazy
    private ChamadoService chamadoService;
    @Resource
    private EnvioEmailService envioEmailService;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private AdminUserService adminUserService;

    private ExecutorAd executor;

    @PostConstruct
    void iniciar() {
        try {
            executor = switch (props.getAd().getModo()) {
                case "simulado" -> new ExecutorAdSimulado();
                case "ssh" -> new ExecutorAdSsh(props.getAd().getSsh());
                default -> null;
            };
        } catch (IllegalStateException e) {
            // configuração incompleta não derruba o portal: a automação fica desligada e o motivo vai para o log
            log.error("[ExecucaoAd][automação no AD desligada: {}]", e.getMessage());
            executor = null;
        }
        log.info("[ExecucaoAd][modo de execução no AD: {}]", executor == null ? "desligado" : executor.modo());
    }

    /** Usado nos testes e na tela para mostrar o modo atual. */
    public String modo() {
        return executor == null ? "desligado" : executor.modo();
    }

    /** Pausa geral: as operações entram na fila, mas nenhuma roda até retomar. */
    public CatalogoVOs.PausaAd pausa() {
        Map<String, Object> p = execucaoMapper.selectPausa();
        CatalogoVOs.PausaAd v = new CatalogoVOs.PausaAd();
        v.setPausada(p != null && Boolean.TRUE.equals(p.get("pausada")));
        if (p != null) {
            v.setMotivo((String) p.get("motivo"));
            Object quem = p.get("alterado_por");
            if (quem instanceof Number n) {
                AdminUserDO u = adminUserMapper.selectById(n.longValue());
                v.setAlteradoPor(u == null ? null : u.getNickname());
            }
            Object em = p.get("alterado_em");
            v.setAlteradoEm(em instanceof java.sql.Timestamp t ? t.toLocalDateTime() : em instanceof LocalDateTime l ? l : null);
        }
        return v;
    }

    /** Só o Administrador; fica na auditoria */
    public void pausar(boolean pausada, String motivo, Long userId) {
        String m = motivo == null || motivo.isBlank() ? null : motivo.strip();
        execucaoMapper.atualizarPausa(pausada, pausada ? m : null, userId);
        auditoria.registrar(pausada ? "ad.automacao_pausada" : "ad.automacao_retomada", userId, null,
                m == null ? Map.of() : Map.of("motivo", m));
        log.warn("[pausar][automação no AD {} por {}]", pausada ? "pausada" : "retomada", userId);
    }

    // ------------------------------------------------------------------ ciclo

    /**
     * @param automacaoLigada do formulário; desligada, a operação espera um técnico confirmar (depois da aprovação, se houver)
     */
    public void criar(Long chamadoId, String acao, Map<String, String> dados, boolean aguardaAprovacao, boolean automacaoLigada) {
        execucaoMapper.insert(ExecucaoAdDO.builder().chamadoId(chamadoId).acao(acao).dados(JsonUtils.toJsonString(dados))
                .status(aguardaAprovacao ? "aguardando_aprovacao" : automacaoLigada ? "pronta" : "aguardando_confirmacao")
                .confirmarAntes(!automacaoLigada).tentativas(0).criadoEm(LocalDateTime.now()).build());
    }

    /**
     * Pedido de integração. No sucesso, o chamado fecha sozinho.
     *
     * @param status     pronta | aguardando_confirmacao | aguardando_aprovacao
     * @param executarEm data futura para rodar; vazio = assim que possível
     */
    public void criarDeIntegracao(Long chamadoId, String acao, Map<String, String> dados, String status, LocalDateTime executarEm,
                                  boolean confirmarAntes) {
        execucaoMapper.insert(ExecucaoAdDO.builder().chamadoId(chamadoId).acao(acao).dados(JsonUtils.toJsonString(dados))
                .status(status).confirmarAntes(confirmarAntes).tentativas(0).proximaTentativa(executarEm).fecharAoConcluir(true).criadoEm(LocalDateTime.now()).build());
    }

    /** Um técnico confirma o pedido que estava esperando. */
    @Transactional(rollbackFor = Exception.class)
    public void confirmar(Long id, Long userId) {
        ExecucaoAdDO e = obter(id);
        if (!"aguardando_confirmacao".equals(e.getStatus())) {
            throw exception(EXECUCAO_ESTADO_INVALIDO);
        }
        execucaoMapper.updateById(ExecucaoAdDO.builder().id(id).status("pronta").build());
        auditoria.registrar("ad.execucao_confirmada", userId, null, Map.of("execucao", id, "chamado", e.getChamadoId()));
        chamadoService.acompanhamentoSistema(e.getChamadoId(), userId, "Operação no AD confirmada.", true);
    }

    /**
     * Cancela o pedido da integração que ainda não rodou (ex.: readmissão antes da data).
     *
     * @return false se a operação já rodou ou está rodando
     */
    @DataPermission(enable = false)
    public boolean cancelarDeIntegracao(Long chamadoId, String motivo) {
        ExecucaoAdDO e = execucaoMapper.selectByChamadoId(chamadoId);
        if (e == null || !Set.of("pronta", "aguardando_confirmacao", "aguardando_aprovacao").contains(e.getStatus())) {
            return false;
        }
        execucaoMapper.updateById(ExecucaoAdDO.builder().id(e.getId()).status("cancelada").mensagem(motivo).build());
        chamadoService.acompanhamentoSistema(e.getChamadoId(), null, motivo, true);
        chamadoService.solucionarSistema(e.getChamadoId(), motivo);
        chamadoService.fecharAutomatico(e.getChamadoId());
        return true;
    }

    public void liberar(Long chamadoId) {
        ExecucaoAdDO e = execucaoMapper.selectByChamadoId(chamadoId);
        if (e != null && "aguardando_aprovacao".equals(e.getStatus())) {
            // formulário com a automação desligada: aprovado, ainda espera um técnico confirmar
            execucaoMapper.updateById(ExecucaoAdDO.builder().id(e.getId())
                    .status(Boolean.TRUE.equals(e.getConfirmarAntes()) ? "aguardando_confirmacao" : "pronta").build());
        }
    }

    public void cancelarPorRecusa(Long chamadoId) {
        ExecucaoAdDO e = execucaoMapper.selectByChamadoId(chamadoId);
        if (e != null && "aguardando_aprovacao".equals(e.getStatus())) {
            execucaoMapper.updateById(ExecucaoAdDO.builder().id(e.getId()).status("recusada")
                    .mensagem("Pedido recusado na aprovação").build());
        }
    }

    /** Roda o que estiver pronto (chamado pela tarefa agendada). @return quantas foram processadas */
    @DataPermission(enable = false)
    public int processarFila() {
        if (executor == null || execucaoMapper.pausada()) {
            return 0;
        }
        List<Long> presas = execucaoMapper.marcarInterrompidas(Math.max(300, props.getAd().getSsh().getTempoLimiteSeg() * 3));
        if (!presas.isEmpty()) {
            log.warn("[processarFila][{} execuções interrompidas marcadas como erro]", presas.size());
            execucaoMapper.selectBatchIds(presas).forEach(e -> sino.avisarErroAd(e.getChamadoId(), e.getAcao()));
        }
        int n = 0;
        for (Long id : execucaoMapper.selectIdsProntas(20)) {
            if (execucaoMapper.reivindicar(id) == 1) {
                executar(execucaoMapper.selectById(id));
                n++;
            }
        }
        return n;
    }

    private void executar(ExecucaoAdDO e) {
        if (ACOES_COM_SENHA.contains(e.getAcao()) && !cifrador.configurado()) {
            // sem chave-mestra a senha provisória não teria onde ficar com segurança: não executa
            terminar(e, "erro", "Defina CO_TI_CHAVE_MESTRA no servidor: sem ela a senha provisória não pode ser guardada", null, null);
            chamadoService.acompanhamentoSistema(e.getChamadoId(), null,
                    "Automação no AD não executada: o servidor não tem a chave-mestra configurada.", true);
            return;
        }
        String saida;
        try {
            saida = executor.executar(e.getAcao(), e.getDados());
        } catch (Exception ex) {
            falhaDeInfraestrutura(e, ex);
            return;
        }
        Map<String, Object> r;
        try {
            r = JsonUtils.parseObject(saida, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            r = null;
        }
        if (r == null) {
            falhaDeInfraestrutura(e, new IllegalStateException("Saída inválida do script"));
            return;
        }
        if (!Boolean.TRUE.equals(r.get("sucesso"))) {
            String erro = String.valueOf(Optional.ofNullable(r.get("erro")).orElse("Falha sem mensagem"));
            terminar(e, "erro", erro, JsonUtils.toJsonString(r), null);
            chamadoService.acompanhamentoSistema(e.getChamadoId(), null, "Automação no AD falhou: " + erro
                    + " — um técnico precisa verificar.", true);
            return;
        }
        Object senha = r.remove("senha");
        String cifrada = null;
        if (senha != null && !String.valueOf(senha).isBlank()) {
            cifrada = cifrador.cifrar(String.valueOf(senha), contexto(e.getId()));
        }
        String mensagem = String.valueOf(Optional.ofNullable(r.get("mensagem")).orElse("Operação concluída"));
        terminar(e, "sucesso", mensagem, JsonUtils.toJsonString(r), cifrada);
        chamadoService.acompanhamentoSistema(e.getChamadoId(), null, "Resultado da automação no AD: "
                + JsonUtils.toJsonString(r), true);
        if (Boolean.TRUE.equals(e.getFecharAoConcluir())) {
            desativarNoPortal(r.get("login"), e.getChamadoId());
            chamadoService.solucionarSistema(e.getChamadoId(), mensagem);
            chamadoService.fecharAutomatico(e.getChamadoId());
            return;
        }
        String porEmail = cifrada == null ? null : entregarPorEmail(e, String.valueOf(senha));
        chamadoService.solucionarSistema(e.getChamadoId(), mensagem + (cifrada == null ? ""
                : porEmail != null ? ". A senha provisória foi enviada ao e-mail pessoal informado no pedido (" + porEmail
                + "). No primeiro acesso será pedida a troca."
                : ". A senha provisória é entregue UMA vez a quem pediu: no WhatsApp da TI, respondendo *SENHA*, ou em "
                + "\"Meus chamados\" (botão \"Ver senha provisória\"). No primeiro acesso será pedida a troca."));
    }

    /** Encerra na hora o acesso ao portal; a sincronização com o AD só veria a conta desativada depois. */
    private void desativarNoPortal(Object login, Long chamadoId) {
        AdminUserDO u = login == null ? null : adminUserMapper.selectByUsername(String.valueOf(login));
        if (u == null || !CommonStatusEnum.isEnable(u.getStatus())) {
            return;
        }
        try {
            adminUserService.updateUserStatus(u.getId(), CommonStatusEnum.DISABLE.getStatus());
            auditoria.registrar("ad.usuario_desativado", u.getId(), u.getUsername(), Map.of("motivo", "integração", "chamado", chamadoId));
        } catch (RuntimeException ex) {
            log.error("[desativarNoPortal][conta {} do chamado {}: {}]", u.getUsername(), chamadoId, ex.getMessage());
            chamadoService.acompanhamentoSistema(chamadoId, null, "A conta foi bloqueada no AD, mas não foi possível desativá-la no portal: "
                    + "um técnico precisa verificar.", true);
        }
    }

    /**
     * Pedido feito pela tela de login ({@code entrega_senha=email}): quem pediu não está autenticado, então a senha vai
     * para o e-mail pessoal do formulário (o aprovador viu esse endereço antes de aprovar) e sai do banco.
     *
     * @return o e-mail mascarado, ou null se não foi por e-mail (fica para o portal e o canal)
     */
    private String entregarPorEmail(ExecucaoAdDO e, String senha) {
        Map<String, String> dados = JsonUtils.parseObject(e.getDados(), new TypeReference<Map<String, String>>() {
        });
        String para = dados == null ? null : dados.get("email_pessoal");
        if (dados == null || !"email".equals(dados.get("entrega_senha")) || para == null || !para.contains("@")) {
            return null;
        }
        ChamadoDO ch = chamadoMapper.selectById(e.getChamadoId());
        if (!envioEmailService.enfileirarSenha(e.getChamadoId(), para, ch == null ? "" : ch.getTitulo(), senha)) {
            chamadoService.acompanhamentoSistema(e.getChamadoId(), null, "O pedido veio da tela de login e a senha provisória"
                    + " deveria ir por e-mail, mas o envio de e-mails está desligado: entregue a senha por outro meio.", true);
            return null;
        }
        execucaoMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ExecucaoAdDO>()
                .eq(ExecucaoAdDO::getId, e.getId()).set(ExecucaoAdDO::getSenhaCifrada, null)
                .set(ExecucaoAdDO::getSenhaVistaEm, LocalDateTime.now()));
        String mascarado = mascararEmail(para);
        auditoria.registrar("ad.senha_provisoria_email", null, null, Map.of("chamado", e.getChamadoId(), "acao", e.getAcao(),
                "email", mascarado));
        return mascarado;
    }

    /** "maria.souza@gmail.com" → "m•••••••••@gmail.com" */
    public static String mascararEmail(String email) {
        String s = email == null ? "" : email.strip();
        int arroba = s.indexOf('@');
        return arroba <= 1 ? "•••" + s.substring(Math.max(arroba, 0)) : s.charAt(0) + "•".repeat(arroba - 1) + s.substring(arroba);
    }

    private void falhaDeInfraestrutura(ExecucaoAdDO e, Exception ex) {
        int tentativas = e.getTentativas() == null ? 1 : e.getTentativas();
        log.warn("[executar][execução {} tentativa {}: {}]", e.getId(), tentativas, ex.getMessage());
        if (tentativas >= props.getAd().getTentativas()) {
            terminar(e, "erro", "Falha de comunicação com o AD: " + ex.getMessage(), null, null);
            chamadoService.acompanhamentoSistema(e.getChamadoId(), null, "Automação no AD falhou depois de "
                    + tentativas + " tentativas (" + ex.getMessage() + ").", true);
        } else {
            int espera = ESPERA_MIN[Math.min(tentativas - 1, ESPERA_MIN.length - 1)];
            execucaoMapper.updateById(ExecucaoAdDO.builder().id(e.getId()).status("pronta")
                    .proximaTentativa(LocalDateTime.now().plusMinutes(espera))
                    .mensagem("Tentativa " + tentativas + " falhou: " + ex.getMessage()).build());
        }
    }

    private void terminar(ExecucaoAdDO e, String status, String mensagem, String resultado, String senhaCifrada) {
        execucaoMapper.updateById(ExecucaoAdDO.builder().id(e.getId()).status(status)
                .mensagem(mensagem.length() > 2000 ? mensagem.substring(0, 2000) : mensagem)
                .resultado(resultado).senhaCifrada(senhaCifrada).executadoEm(LocalDateTime.now()).build());
        if ("erro".equals(status)) {
            sino.avisarErroAd(e.getChamadoId(), e.getAcao());
        }
    }

    // ------------------------------------------------------------------ ações manuais

    @Transactional(rollbackFor = Exception.class)
    public void repetir(Long id) {
        ExecucaoAdDO e = obter(id);
        if (!"erro".equals(e.getStatus()) && !"cancelada".equals(e.getStatus())) {
            throw exception(EXECUCAO_ESTADO_INVALIDO);
        }
        execucaoMapper.updateById(ExecucaoAdDO.builder().id(id).status("pronta").tentativas(0).build());
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancelar(Long id, String motivo) {
        ExecucaoAdDO e = obter(id);
        if ("sucesso".equals(e.getStatus()) || "executando".equals(e.getStatus())) {
            throw exception(EXECUCAO_ESTADO_INVALIDO);
        }
        execucaoMapper.updateById(ExecucaoAdDO.builder().id(id).status("cancelada")
                .mensagem(motivo == null || motivo.isBlank() ? "Cancelada por um técnico" : motivo).build());
    }

    /**
     * O solicitante vê a senha provisória uma única vez; depois ela é apagada do banco.
     * Quem pode ver é conferido pelo ChamadoService (só o solicitante).
     */
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public String revelarSenha(Long chamadoId, Long userId) {
        ExecucaoAdDO e = execucaoMapper.selectByChamadoId(chamadoId);
        if (e == null || e.getSenhaCifrada() == null) {
            throw exception(EXECUCAO_SENHA_INDISPONIVEL);
        }
        String senha = cifrador.decifrar(e.getSenhaCifrada(), contexto(e.getId()));
        execucaoMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ExecucaoAdDO>()
                .eq(ExecucaoAdDO::getId, e.getId()).set(ExecucaoAdDO::getSenhaCifrada, null)
                .set(ExecucaoAdDO::getSenhaVistaEm, LocalDateTime.now()));
        auditoria.registrar("ad.senha_provisoria_vista", userId, null, Map.of("chamado", chamadoId, "acao", e.getAcao()));
        return senha;
    }

    // ------------------------------------------------------------------ consulta

    public ExecucaoAdDO doChamado(Long chamadoId) {
        return execucaoMapper.selectByChamadoId(chamadoId);
    }

    public Map<Long, ExecucaoAdDO> dosChamados(Collection<Long> ids) {
        Map<Long, ExecucaoAdDO> m = new HashMap<>();
        if (!ids.isEmpty()) {
            execucaoMapper.selectList(ExecucaoAdDO::getChamadoId, ids).forEach(e -> m.put(e.getChamadoId(), e));
        }
        return m;
    }

    /** Situações que pedem alguém: a operação falhou de vez ou espera um técnico confirmar */
    static final List<String> ATENCAO = List.of("erro", "aguardando_confirmacao");
    static final int MAX_EXPORTAR = 20_000;

    /** Fila para a equipe técnica. A senha cifrada nunca sai daqui. */
    @DataPermission(enable = false)
    public PageResult<CatalogoVOs.ExecucaoResp> pagina(PageParam p, CatalogoVOs.ExecucaoFiltro f) {
        PageResult<ExecucaoAdDO> r = execucaoMapper.selectPage(p, consulta(f));
        Map<Long, String> titulos = titulos(r.getList());
        return new PageResult<>(r.getList().stream().map(e -> resposta(e, titulos)).toList(), r.getTotal());
    }

    /** Quantas há em cada situação, para os contadores do topo da tela */
    public Map<String, Long> contagens() {
        Map<String, Long> m = new LinkedHashMap<>();
        execucaoMapper.selectMaps(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ExecucaoAdDO>()
                        .select("status", "count(*) AS total").groupBy("status"))
                .forEach(l -> m.put(String.valueOf(l.get("status")), ((Number) l.get("total")).longValue()));
        return m;
    }

    /**
     * Planilha das execuções do filtro, sem os dados do formulário (CPF, nascimento, e-mail pessoal) e sem o resultado do
     * script. Só Administrador (regra das planilhas); fica na auditoria.
     */
    @DataPermission(enable = false)
    public List<cn.iocoder.yudao.framework.excel.core.util.Planilha.Aba> planilha(CatalogoVOs.ExecucaoFiltro f, Long userId) {
        List<ExecucaoAdDO> lista = execucaoMapper.selectList(consulta(f).last("LIMIT " + MAX_EXPORTAR));
        Map<Long, String> titulos = titulos(lista);
        List<List<Object>> linhas = new ArrayList<>();
        for (ExecucaoAdDO e : lista) {
            CatalogoVOs.ExecucaoResp v = resposta(e, titulos);
            linhas.add(new ArrayList<>(java.util.Arrays.asList(e.getChamadoId(), v.getChamadoTitulo(), e.getAcao(), v.getConta(),
                    v.getPessoa(), e.getStatus(), e.getTentativas(), e.getMensagem(),
                    cn.iocoder.yudao.framework.excel.core.util.Planilha.dataHora(e.getCriadoEm()),
                    cn.iocoder.yudao.framework.excel.core.util.Planilha.dataHora(e.getExecutadoEm()))));
        }
        auditoria.registrar("ad.execucoes_exportar", userId, null, Map.of("linhas", linhas.size()));
        return List.of(new cn.iocoder.yudao.framework.excel.core.util.Planilha.Aba("Execuções no AD", List.of("Chamado", "Pedido",
                "Operação", "Conta no AD", "Pessoa", "Situação", "Tentativas", "Mensagem", "Criada em", "Executada em"), linhas));
    }

    private LambdaQueryWrapperX<ExecucaoAdDO> consulta(CatalogoVOs.ExecucaoFiltro f) {
        LambdaQueryWrapperX<ExecucaoAdDO> w = new LambdaQueryWrapperX<>();
        if ("atencao".equals(f.getStatus())) {
            w.in(ExecucaoAdDO::getStatus, ATENCAO);
        } else {
            w.eqIfPresent(ExecucaoAdDO::getStatus, f.getStatus() == null || f.getStatus().isBlank() ? null : f.getStatus());
        }
        w.eqIfPresent(ExecucaoAdDO::getChamadoId, f.getChamadoId());
        w.eqIfPresent(ExecucaoAdDO::getAcao, f.getAcao() == null || f.getAcao().isBlank() ? null : f.getAcao());
        if (f.getTexto() != null && !f.getTexto().isBlank()) {
            String t = "%" + f.getTexto().strip().toLowerCase(java.util.Locale.ROOT).replace("\\", "\\\\")
                    .replace("%", "\\%").replace("_", "\\_") + "%";
            w.and(x -> x.apply("lower(dados) LIKE {0}", t).or().apply("lower(coalesce(resultado, '')) LIKE {0}", t));
        }
        if (f.getDe() != null) {
            w.ge(ExecucaoAdDO::getCriadoEm, f.getDe().atStartOfDay());
        }
        if (f.getAte() != null) {
            w.lt(ExecucaoAdDO::getCriadoEm, f.getAte().plusDays(1).atStartOfDay());
        }
        return w.orderByDesc(ExecucaoAdDO::getId);
    }

    private Map<Long, String> titulos(List<ExecucaoAdDO> lista) {
        Map<Long, String> titulos = new HashMap<>();
        if (!lista.isEmpty()) {
            chamadoMapper.selectBatchIds(lista.stream().map(ExecucaoAdDO::getChamadoId).distinct().toList())
                    .forEach(c -> titulos.put(c.getId(), c.getTitulo()));
        }
        return titulos;
    }

    private static CatalogoVOs.ExecucaoResp resposta(ExecucaoAdDO e, Map<Long, String> titulos) {
        CatalogoVOs.ExecucaoResp v = new CatalogoVOs.ExecucaoResp();
        v.setId(e.getId());
        v.setChamadoId(e.getChamadoId());
        v.setChamadoTitulo(titulos.getOrDefault(e.getChamadoId(), "(excluído)"));
        v.setAcao(e.getAcao());
        v.setStatus(e.getStatus());
        v.setTentativas(e.getTentativas());
        v.setProximaTentativa(e.getProximaTentativa());
        v.setMensagem(e.getMensagem());
        v.setResultado(e.getResultado());
        Map<String, Object> dados = json(e.getDados());
        Map<String, Object> resultado = json(e.getResultado());
        v.setCampos(campos(dados));
        v.setConta(conta(dados, resultado));
        Object nome = dados.get("nome_completo");
        v.setPessoa(nome == null || String.valueOf(nome).isBlank() ? null : String.valueOf(nome));
        v.setSenhaGuardada(e.getSenhaCifrada() != null);
        v.setSenhaVistaEm(e.getSenhaVistaEm());
        v.setCriadoEm(e.getCriadoEm());
        v.setExecutadoEm(e.getExecutadoEm());
        return v;
    }

    /**
     * A conta afetada: o login que o script devolveu (numa criação concluída) ou o campo de login do formulário
     * (login_usuario_reset, login_usuario_desativar...). Não o login de quem pediu.
     */
    static String conta(Map<String, Object> dados, Map<String, Object> resultado) {
        Object r = resultado.get("login");
        if (r != null && !String.valueOf(r).isBlank()) {
            return String.valueOf(r);
        }
        for (Map.Entry<String, Object> d : dados.entrySet()) {
            if (d.getKey().startsWith("login_usuario") && d.getValue() != null && !String.valueOf(d.getValue()).isBlank()) {
                return String.valueOf(d.getValue());
            }
        }
        Object l = dados.get("login");
        return l == null || String.valueOf(l).isBlank() ? null : String.valueOf(l);
    }

    /** "data_nascimento" → "Data nascimento"; o número do chamado já aparece na linha */
    static List<CatalogoVOs.Campo> campos(Map<String, Object> dados) {
        List<CatalogoVOs.Campo> out = new ArrayList<>();
        dados.forEach((k, val) -> {
            if (!"chamado_id".equals(k) && val != null && !String.valueOf(val).isBlank()) {
                String rotulo = k.replace('_', ' ').strip();
                rotulo = rotulo.isEmpty() ? k : Character.toUpperCase(rotulo.charAt(0)) + rotulo.substring(1);
                out.add(new CatalogoVOs.Campo(rotulo, String.valueOf(val)));
            }
        });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> json(String s) {
        if (s == null || s.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> m = JsonUtils.parseObject(s, LinkedHashMap.class);
            return m == null ? new LinkedHashMap<>() : m;
        } catch (RuntimeException ex) {
            return new LinkedHashMap<>();
        }
    }

    private ExecucaoAdDO obter(Long id) {
        ExecucaoAdDO e = id == null ? null : execucaoMapper.selectById(id);
        if (e == null) {
            throw exception(EXECUCAO_NAO_EXISTE);
        }
        return e;
    }

    private static String contexto(Long execucaoId) {
        return "execucao-ad:" + execucaoId;
    }

}
