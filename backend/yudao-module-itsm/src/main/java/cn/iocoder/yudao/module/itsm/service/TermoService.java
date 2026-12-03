package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.infra.api.websocket.WebSocketSenderApi;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.TermoVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EstoqueItemDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EstoqueMovimentoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EstoqueTipoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.TermoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.EstoqueMappers;
import cn.iocoder.yudao.module.itsm.dal.mysql.TermoMapper;
import cn.iocoder.yudao.module.itsm.dominio.Termo;
import cn.iocoder.yudao.module.itsm.service.email.NotificacaoEmailService;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.notify.NotifySendService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.TERMO_INVALIDO;

/**
 * Termo de responsabilidade digital. Nasce na retirada de um item do estoque (controle por unidade) para um usuário do
 * CO-TI; a pessoa lê e assina em "Meus termos" com o próprio login. Fica guardado o texto exato, o SHA-256 dele, a data,
 * o IP e o navegador. Na devolução, manutenção ou baixa o termo é encerrado: o assinado continua no histórico, o
 * pendente é cancelado.
 */
@Slf4j
@Service
public class TermoService {

    static final String CHAVE_TEXTO = "coti.termo.texto";
    static final String MEUS_TERMOS = "/meus-termos";
    /** Pendente há mais destes dias conta como atrasado (tela do estoque) */
    static final int DIAS_ATRASO = 7;
    /** Lembrete a cada tantos dias enquanto estiver pendente */
    static final int DIAS_LEMBRETE = 3;

    @Resource
    private TermoMapper termoMapper;
    @Resource
    private EstoqueMappers.Item itemMapper;
    @Resource
    private EstoqueMappers.Tipo tipoMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private PessoasDoContato pessoas;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private NotifySendService notifySendService;
    @Resource
    private WebSocketSenderApi webSocketSenderApi;
    @Resource
    private NotificacaoEmailService notificacaoEmailService;
    @Resource
    private AuditoriaService auditoriaService;

    // ------------------------------------------------------------------ ciclo de vida (chamado pelo estoque)

    /** Retirada de um item por unidade para um usuário do CO-TI: cria o termo pendente e avisa a pessoa depois do commit. */
    public void aoRetirar(EstoqueMovimentoDO mov, EstoqueItemDO item, String tipoItem) {
        if (mov.getPessoaId() == null) {
            return; // nome digitado, sem cadastro: segue o termo em papel
        }
        PessoasDoContato.Pessoa p = pessoas.porId(mov.getPessoaId()).orElse(null);
        String nome = mov.getPessoa() != null ? mov.getPessoa() : p == null ? "#" + mov.getPessoaId() : p.nome();
        AdminUserDO entregou = mov.getUserId() == null ? null : adminUserMapper.selectById(mov.getUserId());
        Long id = jdbcTemplate.queryForObject("SELECT nextval('itsm.termo_seq')", Long.class);
        String doc = Termo.documento(new Termo.Dados(id, nome, p == null ? null : p.login(), mov.getDestino(), texto(), tipoItem,
                item.getDescricao(), item.getIdentificador(), item.getLinha(), item.getPatrimonio(), mov.getChamadoId(),
                mov.getQuando(), entregou == null ? null : entregou.getNickname()));
        TermoDO t = TermoDO.builder().id(id).movimentoId(mov.getId()).itemId(item.getId()).userId(mov.getPessoaId()).pessoa(cortar(nome, 150))
                .documento(doc).hash(Termo.hash(doc)).situacao(Termo.PENDENTE).entreguePor(mov.getUserId())
                .avisadoEm(LocalDateTime.now()).build();
        termoMapper.insert(t);
        depoisDoCommit(() -> avisar(t, item.getDescricao()));
    }

    /** O item deixou de estar com a pessoa (devolução, manutenção ou baixa): encerra os termos abertos dele. */
    public void aoSairDeUso(Long itemId, String motivo) {
        LocalDateTime agora = LocalDateTime.now();
        termoMapper.update(null, new LambdaUpdateWrapper<TermoDO>().eq(TermoDO::getItemId, itemId).eq(TermoDO::getSituacao, Termo.PENDENTE)
                .set(TermoDO::getSituacao, Termo.CANCELADO).set(TermoDO::getEncerradoEm, agora)
                .set(TermoDO::getEncerramento, cortar(motivo + " antes da assinatura", 200)));
        termoMapper.update(null, new LambdaUpdateWrapper<TermoDO>().eq(TermoDO::getItemId, itemId).eq(TermoDO::getSituacao, Termo.ASSINADO)
                .isNull(TermoDO::getEncerradoEm).set(TermoDO::getEncerradoEm, agora).set(TermoDO::getEncerramento, cortar(motivo, 200)));
    }

    /** Termo de cada retirada, para o histórico do item (sem o texto). */
    public Map<Long, TermoDO> dosMovimentos(Collection<Long> movimentoIds) {
        if (movimentoIds.isEmpty()) {
            return Map.of();
        }
        return termoMapper.selectList(new LambdaQueryWrapperX<TermoDO>()
                        .select(TermoDO::getId, TermoDO::getMovimentoId, TermoDO::getSituacao, TermoDO::getAssinadoEm)
                        .in(TermoDO::getMovimentoId, movimentoIds))
                .stream().collect(Collectors.toMap(TermoDO::getMovimentoId, Function.identity(), (a, b) -> a));
    }

    // ------------------------------------------------------------------ a pessoa

    public List<TermoVOs.Resp> meus(Long userId) {
        List<TermoDO> l = termoMapper.selectList(new LambdaQueryWrapperX<TermoDO>().eq(TermoDO::getUserId, userId)
                .ne(TermoDO::getSituacao, Termo.CANCELADO).orderByDesc(TermoDO::getId));
        // pendentes primeiro
        List<TermoVOs.Resp> r = new ArrayList<>(converter(l, true));
        r.sort(Comparator.comparing((TermoVOs.Resp x) -> !Termo.PENDENTE.equals(x.getSituacao())));
        return r;
    }

    public long meusPendentes(Long userId) {
        return termoMapper.selectCount(new LambdaQueryWrapperX<TermoDO>().eq(TermoDO::getUserId, userId).eq(TermoDO::getSituacao, Termo.PENDENTE));
    }

    @Transactional(rollbackFor = Exception.class)
    public TermoVOs.Resp assinar(TermoVOs.AssinarReq req, Long userId, String ip, String navegador) {
        TermoDO t = termoMapper.selectByIdParaAtualizar(req.getId());
        if (t == null || !t.getUserId().equals(userId)) {
            throw exception(TERMO_INVALIDO, "Termo não encontrado");
        }
        if (!Termo.PENDENTE.equals(t.getSituacao())) {
            throw exception(TERMO_INVALIDO, Termo.ASSINADO.equals(t.getSituacao()) ? "Este termo já foi assinado" : "Este termo foi cancelado");
        }
        if (!Termo.integro(t.getDocumento(), t.getHash())) {
            log.error("[assinar][termo {} com o documento diferente do hash]", t.getId());
            throw exception(TERMO_INVALIDO, "O documento deste termo foi alterado; avise a equipe de TI");
        }
        if (!t.getHash().equalsIgnoreCase(req.getHash().strip())) {
            throw exception(TERMO_INVALIDO, "O termo mudou desde que a tela foi aberta; abra de novo e confira");
        }
        LocalDateTime agora = LocalDateTime.now();
        termoMapper.update(null, new LambdaUpdateWrapper<TermoDO>().eq(TermoDO::getId, t.getId()).eq(TermoDO::getSituacao, Termo.PENDENTE)
                .set(TermoDO::getSituacao, Termo.ASSINADO).set(TermoDO::getAssinadoEm, agora)
                .set(TermoDO::getIp, cortar(ip, 64)).set(TermoDO::getNavegador, cortar(navegador, 300)));
        auditoriaService.registrar("itsm.termo_assinado", userId, null, Map.of("termo", t.getId(), "hash", t.getHash()));
        return converter(List.of(termoMapper.selectById(t.getId())), true).get(0);
    }

    // ------------------------------------------------------------------ a equipe do estoque

    public PageResult<TermoVOs.Resp> pagina(TermoVOs.PaginaReq req) {
        PageResult<TermoDO> p = termoMapper.selectPage(req, filtro(req));
        return new PageResult<>(converter(p.getList(), false), p.getTotal());
    }

    public TermoVOs.Resp obter(Long id) {
        TermoDO t = termoMapper.selectById(id);
        if (t == null) {
            throw exception(TERMO_INVALIDO, "Termo não encontrado");
        }
        return converter(List.of(t), true).get(0);
    }

    /** Termo da própria pessoa, com o texto. */
    public TermoVOs.Resp meu(Long id, Long userId) {
        TermoDO t = termoMapper.selectById(id);
        if (t == null || !t.getUserId().equals(userId)) {
            throw exception(TERMO_INVALIDO, "Termo não encontrado");
        }
        return converter(List.of(t), true).get(0);
    }

    public TermoVOs.Contagens contagens() {
        TermoVOs.Contagens c = new TermoVOs.Contagens();
        c.setPendentes(termoMapper.selectCount(TermoDO::getSituacao, Termo.PENDENTE));
        c.setAtrasados(termoMapper.selectCount(new LambdaQueryWrapperX<TermoDO>().eq(TermoDO::getSituacao, Termo.PENDENTE)
                .lt(TermoDO::getCreateTime, LocalDateTime.now().minusDays(DIAS_ATRASO))));
        c.setAssinados(termoMapper.selectCount(TermoDO::getSituacao, Termo.ASSINADO));
        return c;
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancelar(TermoVOs.CancelarReq req, Long userId) {
        TermoDO t = termoMapper.selectByIdParaAtualizar(req.getId());
        if (t == null) {
            throw exception(TERMO_INVALIDO, "Termo não encontrado");
        }
        if (!Termo.PENDENTE.equals(t.getSituacao())) {
            throw exception(TERMO_INVALIDO, "Só o termo pendente pode ser cancelado; o assinado fica no histórico");
        }
        termoMapper.update(null, new LambdaUpdateWrapper<TermoDO>().eq(TermoDO::getId, t.getId())
                .set(TermoDO::getSituacao, Termo.CANCELADO).set(TermoDO::getEncerradoEm, LocalDateTime.now())
                .set(TermoDO::getEncerramento, cortar("Cancelado: " + req.getMotivo().strip(), 200)));
        auditoriaService.registrar("itsm.termo_cancelado", userId, null, Map.of("termo", t.getId(), "motivo", req.getMotivo().strip()));
    }

    /** Avisa de novo a pessoa (sino e e-mail). */
    public void reavisar(Long id) {
        TermoDO t = termoMapper.selectById(id);
        if (t == null || !Termo.PENDENTE.equals(t.getSituacao())) {
            throw exception(TERMO_INVALIDO, "Só o termo pendente pode ser lembrado");
        }
        EstoqueItemDO i = itemMapper.selectById(t.getItemId());
        termoMapper.update(null, new LambdaUpdateWrapper<TermoDO>().eq(TermoDO::getId, id).set(TermoDO::getAvisadoEm, LocalDateTime.now()));
        avisar(t, i == null ? "equipamento" : i.getDescricao());
    }

    /** Lembrete dos pendentes, a cada {@value #DIAS_LEMBRETE} dias por termo. */
    @DataPermission(enable = false)
    public int lembrar() {
        LocalDateTime limite = LocalDateTime.now().minusDays(DIAS_LEMBRETE);
        List<TermoDO> l = termoMapper.selectList(new LambdaQueryWrapperX<TermoDO>()
                .select(TermoDO::getId, TermoDO::getItemId, TermoDO::getUserId, TermoDO::getPessoa)
                .eq(TermoDO::getSituacao, Termo.PENDENTE)
                .and(w -> w.isNull(TermoDO::getAvisadoEm).or().lt(TermoDO::getAvisadoEm, limite))
                .orderByAsc(TermoDO::getId).last("LIMIT 300"));
        if (l.isEmpty()) {
            return 0;
        }
        Map<Long, EstoqueItemDO> itens = itemMapper.selectByIds(l.stream().map(TermoDO::getItemId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(EstoqueItemDO::getId, Function.identity()));
        for (TermoDO t : l) {
            termoMapper.update(null, new LambdaUpdateWrapper<TermoDO>().eq(TermoDO::getId, t.getId()).set(TermoDO::getAvisadoEm, LocalDateTime.now()));
            EstoqueItemDO i = itens.get(t.getItemId());
            avisar(t, i == null ? "equipamento" : i.getDescricao());
        }
        return l.size();
    }

    public List<Planilha.Aba> planilha(TermoVOs.PaginaReq req) {
        List<List<Object>> linhas = converter(termoMapper.selectList(filtro(req).last("LIMIT 20000")), false).stream()
                .<List<Object>>map(t -> Arrays.asList(t.getId(), rotulo(t.getSituacao()), t.getPessoa(), t.getLogin(), t.getTipoItem(),
                        t.getItem(), t.getIdentificador(), t.getCriadoEm(), t.getEntreguePor(), t.getAssinadoEm(), t.getIp(),
                        t.getEncerradoEm(), t.getEncerramento(), t.getHash())).toList();
        return List.of(new Planilha.Aba("Termos", List.of("Nº", "Situação", "Pessoa", "Login", "Tipo", "Item", "IMEI/ICCID/Série",
                "Entregue em", "Entregue por", "Assinado em", "IP da assinatura", "Encerrado em", "Encerramento",
                "Código de verificação"), linhas));
    }

    // ------------------------------------------------------------------ texto do termo

    public String texto() {
        List<String> l = jdbcTemplate.queryForList("SELECT value FROM infra_config WHERE config_key = ? AND deleted = 0", String.class, CHAVE_TEXTO);
        return l.isEmpty() || l.get(0) == null || l.get(0).isBlank() ? Termo.TEXTO_PADRAO : l.get(0).strip();
    }

    /** Vale para os próximos termos; os que já existem guardam o texto da época. Vazio volta ao padrão. */
    public void salvarTexto(String texto, Long userId) {
        String erro = Termo.erroDoTexto(texto);
        if (erro != null) {
            throw exception(TERMO_INVALIDO, erro);
        }
        String t = texto == null ? "" : texto.strip();
        if (jdbcTemplate.update("UPDATE infra_config SET value = ?, update_time = now() WHERE config_key = ? AND deleted = 0", t, CHAVE_TEXTO) == 0) {
            jdbcTemplate.update("""
                    INSERT INTO infra_config (id, category, type, name, config_key, value, visible, remark, creator, updater, deleted)
                    VALUES (nextval('infra_config_seq'), 'coti', 1, 'Texto do termo de responsabilidade', ?, ?, true,
                            'Estoque GTI → Termos → Texto do termo', '1', '1', 0)
                    """, CHAVE_TEXTO, t);
        }
        auditoriaService.registrar("itsm.termo_texto", userId, null, Map.of("tamanho", t.length()));
    }

    // ------------------------------------------------------------------ internos

    private LambdaQueryWrapperX<TermoDO> filtro(TermoVOs.PaginaReq req) {
        LambdaQueryWrapperX<TermoDO> q = new LambdaQueryWrapperX<TermoDO>()
                .eqIfPresent(TermoDO::getSituacao, vazioNulo(req.getSituacao()))
                .eqIfPresent(TermoDO::getUserId, req.getUserId());
        q.select(TermoDO.class, c -> !"documento".equals(c.getColumn())); // a lista não precisa do texto
        if (req.getPendenteHaDias() != null) {
            q.eq(TermoDO::getSituacao, Termo.PENDENTE).lt(TermoDO::getCreateTime, LocalDateTime.now().minusDays(req.getPendenteHaDias()));
        }
        String busca = vazioNulo(req.getBusca());
        if (busca != null) {
            String b = busca;
            boolean codigo = b.toLowerCase(Locale.ROOT).matches("^[0-9a-f]{8,64}$");
            List<Long> itens = itemMapper.selectList(new LambdaQueryWrapperX<EstoqueItemDO>().select(EstoqueItemDO::getId)
                            .and(w -> w.like(EstoqueItemDO::getDescricao, b).or().like(EstoqueItemDO::getIdentificador, b)
                                    .or().like(EstoqueItemDO::getPatrimonio, b).or().like(EstoqueItemDO::getLinha, b))
                            .last("LIMIT 500"))
                    .stream().map(EstoqueItemDO::getId).toList();
            q.and(w -> {
                w.like(TermoDO::getPessoa, b);
                if (codigo) {
                    w.or().likeRight(TermoDO::getHash, b.toLowerCase(Locale.ROOT));
                }
                if (!itens.isEmpty()) {
                    w.or().in(TermoDO::getItemId, itens);
                }
            });
        }
        return q.orderByDesc(TermoDO::getId);
    }

    private List<TermoVOs.Resp> converter(List<TermoDO> l, boolean comDocumento) {
        if (l.isEmpty()) {
            return List.of();
        }
        Map<Long, EstoqueItemDO> itens = itemMapper.selectByIds(l.stream().map(TermoDO::getItemId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(EstoqueItemDO::getId, Function.identity()));
        Map<Long, EstoqueTipoDO> tipos = tipoMapper.selectList().stream().collect(Collectors.toMap(EstoqueTipoDO::getId, Function.identity()));
        Set<Long> ids = new HashSet<>();
        l.forEach(t -> {
            ids.add(t.getUserId());
            Optional.ofNullable(t.getEntreguePor()).ifPresent(ids::add);
        });
        Map<Long, AdminUserDO> usuarios = adminUserMapper.selectByIds(ids).stream().collect(Collectors.toMap(AdminUserDO::getId, Function.identity()));
        return l.stream().map(t -> {
            TermoVOs.Resp r = new TermoVOs.Resp();
            r.setId(t.getId());
            r.setMovimentoId(t.getMovimentoId());
            r.setItemId(t.getItemId());
            EstoqueItemDO i = itens.get(t.getItemId());
            if (i != null) {
                r.setItem(i.getDescricao());
                r.setIdentificador(i.getIdentificador());
                EstoqueTipoDO tp = tipos.get(i.getTipoId());
                r.setTipoItem(tp == null ? null : tp.getNome());
            }
            r.setUserId(t.getUserId());
            r.setPessoa(t.getPessoa());
            AdminUserDO u = usuarios.get(t.getUserId());
            r.setLogin(u == null ? null : u.getUsername());
            r.setSituacao(t.getSituacao());
            r.setHash(t.getHash());
            r.setCriadoEm(t.getCreateTime());
            r.setAssinadoEm(t.getAssinadoEm());
            r.setIp(t.getIp());
            r.setEncerradoEm(t.getEncerradoEm());
            r.setEncerramento(t.getEncerramento());
            r.setAvisadoEm(t.getAvisadoEm());
            AdminUserDO e = t.getEntreguePor() == null ? null : usuarios.get(t.getEntreguePor());
            r.setEntreguePor(e == null ? null : e.getNickname());
            if (comDocumento) {
                r.setDocumento(t.getDocumento());
                r.setIntegro(Termo.integro(t.getDocumento(), t.getHash()));
                if (Termo.ASSINADO.equals(t.getSituacao()) && t.getAssinadoEm() != null) {
                    r.setCarimbo(Termo.carimbo(t.getPessoa(), r.getLogin(), t.getAssinadoEm(), t.getIp(), t.getHash()));
                }
            }
            return r;
        }).toList();
    }

    /** Sino e e-mail para quem precisa assinar. Falha no aviso não desfaz nada; fica no log. */
    private void avisar(TermoDO t, String item) {
        try {
            AdminUserDO u = adminUserMapper.selectById(t.getUserId());
            if (u == null || !CommonStatusEnum.isEnable(u.getStatus())) {
                return;
            }
            String nomeItem = item == null || item.isBlank() ? "equipamento" : item;
            notifySendService.sendSingleNotifyToAdmin(u.getId(), "coti_termo_pendente",
                    Map.of("termo", t.getId(), "item", nomeItem, "link", MEUS_TERMOS + "?termo=" + t.getId()));
            notificacaoEmailService.avisar("termo-pendente", List.of(u.getId()), Map.of("pessoa", t.getPessoa(), "item", nomeItem),
                    MEUS_TERMOS + "?termo=" + t.getId());
            try {
                webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), u.getId(), "sino", Map.of("termo", t.getId()));
            } catch (Exception ex) {
                log.warn("[avisar][tempo real para {}: {}]", u.getId(), ex.getMessage());
            }
        } catch (Exception e) {
            log.error("[avisar][termo {}]", t.getId(), e);
        }
    }

    private static void depoisDoCommit(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    r.run();
                }
            });
        } else {
            r.run();
        }
    }

    static String rotulo(String situacao) {
        return switch (situacao == null ? "" : situacao) {
            case Termo.PENDENTE -> "Aguardando assinatura";
            case Termo.ASSINADO -> "Assinado";
            case Termo.CANCELADO -> "Cancelado";
            default -> situacao;
        };
    }

    private static String cortar(String s, int max) {
        return s == null ? null : s.length() <= max ? s : s.substring(0, max);
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

}
