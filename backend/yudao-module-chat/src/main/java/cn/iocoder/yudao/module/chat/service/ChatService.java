package cn.iocoder.yudao.module.chat.service;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.chat.controller.admin.vo.ChatVOs;
import cn.iocoder.yudao.module.chat.dal.dataobject.*;
import cn.iocoder.yudao.module.chat.dal.mysql.ChatMappers;
import cn.iocoder.yudao.module.chat.dominio.ChatRegras;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.monitor.UnidadeDoSetorService;
import cn.iocoder.yudao.module.system.service.retencao.RetencaoService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.chat.enums.ErrorCodeConstants.*;

/**
 * Chat interno. O acesso é sempre pela participação na conversa, conferida no servidor em toda leitura e envio; quem não
 * participa recebe "não encontrada". O escopo de unidade fica desligado porque qualquer servidor fala com qualquer outro.
 */
@Slf4j
@Service
@DataPermission(enable = false)
public class ChatService {

    private static final int LIMITE_PAGINA = 100;
    /** Chave do "visto por último" de cada pessoa no Redis, e por quanto tempo ele vale */
    private static final String VISTO = "chat:visto:";
    private static final Duration PRAZO_VISTO = Duration.ofDays(90);
    /** Anexos listados por conversa, no máximo */
    private static final int LIMITE_ANEXOS = 300;

    @Resource
    private ChatMappers.Conversa chatConversaMapper;
    @Resource
    private ChatMappers.Participante chatParticipanteMapper;
    @Resource
    private ChatMappers.Mensagem chatMensagemMapper;
    @Resource
    private ChatMappers.Historico chatHistoricoMapper;
    @Resource
    private ChatMappers.Anexo chatAnexoMapper;
    @Resource
    private ChatMappers.Ausencia chatAusenciaMapper;
    @Resource
    private ChatMappers.Reacao chatReacaoMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private UnidadeDoSetorService unidadeDoSetorService;
    @Resource
    private StringRedisTemplate redis;
    @Resource
    private ApplicationEventPublisher eventos;
    @Resource
    private RetencaoService retencao;

    @Value("${coti.chat.pasta-arquivos:arquivos/chat}")
    private String pastaArquivos;

    // ------------------------------------------------------------------ pessoas e presença

    public List<ChatVOs.Pessoa> pessoas(String busca, Long userId) {
        String t = busca == null ? "" : busca.trim();
        String padrao = "%" + escaparLike(t) + "%";
        List<AdminUserDO> l = adminUserMapper.selectList(new LambdaQueryWrapperX<AdminUserDO>()
                .eq(AdminUserDO::getStatus, CommonStatusEnum.ENABLE.getStatus()).ne(AdminUserDO::getId, userId)
                .and(w -> w.apply("nickname ILIKE {0}", padrao).or().apply("username ILIKE {0}", padrao))
                .orderByAsc(AdminUserDO::getNickname).last("LIMIT 20"));
        Map<Long, String> unidades = unidades(l);
        Map<Long, Boolean> online = presencas(l.stream().map(AdminUserDO::getId).toList());
        Map<Long, Long> vistos = vistos(l.stream().map(AdminUserDO::getId).toList());
        // só o necessário para reconhecer a pessoa: e-mail e celular ficam de fora
        return l.stream().map(u -> {
            ChatVOs.Pessoa p = new ChatVOs.Pessoa();
            p.setId(u.getId());
            p.setNome(u.getNickname());
            p.setAvatar(u.getAvatar());
            p.setUnidade(unidades.get(u.getId()));
            p.setOnline(Boolean.TRUE.equals(online.get(u.getId())));
            p.setInativo(Boolean.FALSE.equals(online.get(u.getId())));
            p.setVistoEm(vistos.get(u.getId()));
            return p;
        }).toList();
    }

    /**
     * O portal avisa a cada minuto enquanto está aberto, dizendo se está à vista ou em segundo plano. Sem aviso dentro do
     * prazo, a pessoa fica fora do chat.
     */
    public void presenca(Long userId, boolean ativo) {
        try {
            redis.opsForValue().set("chat:online:" + userId, ativo ? "1" : "0", ChatRegras.prazoPresenca(ativo));
            if (ativo) {
                // "visto por último": o último momento com o portal à vista
                redis.opsForValue().set(VISTO + userId, String.valueOf(System.currentTimeMillis()), PRAZO_VISTO);
            }
        } catch (RuntimeException e) {
            log.warn("[presenca][{}: {}]", userId, e.getMessage());
        }
    }

    /** Pessoa → quando esteve com o portal à vista pela última vez (ms); quem não aparece há 90 dias fica de fora. */
    private Map<Long, Long> vistos(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            List<Long> lista = new ArrayList<>(ids);
            List<String> v = redis.opsForValue().multiGet(lista.stream().map(i -> VISTO + i).toList());
            Map<Long, Long> r = new HashMap<>();
            for (int i = 0; v != null && i < lista.size(); i++) {
                if (v.get(i) != null && v.get(i).matches("\\d{1,15}")) {
                    r.put(lista.get(i), Long.parseLong(v.get(i)));
                }
            }
            return r;
        } catch (RuntimeException e) {
            log.warn("[visto][{}]", e.getMessage());
            return Map.of();
        }
    }

    /** Pessoa → true (portal à vista) ou false (em segundo plano); quem está fora do chat não entra no mapa. */
    private Map<Long, Boolean> presencas(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            List<Long> lista = new ArrayList<>(ids);
            List<String> v = redis.opsForValue().multiGet(lista.stream().map(i -> "chat:online:" + i).toList());
            Map<Long, Boolean> r = new HashMap<>();
            for (int i = 0; v != null && i < lista.size(); i++) {
                if (v.get(i) != null) {
                    r.put(lista.get(i), !"0".equals(v.get(i)));
                }
            }
            return r;
        } catch (RuntimeException e) {
            // presença é um detalhe: sem o Redis, a conversa continua
            log.warn("[online][{}]", e.getMessage());
            return Map.of();
        }
    }

    // ------------------------------------------------------------------ resposta automática

    public ChatVOs.Ausencia ausencia(Long userId) {
        ChatAusenciaDO a = chatAusenciaMapper.selectOne(ChatAusenciaDO::getUserId, userId);
        ChatVOs.Ausencia r = new ChatVOs.Ausencia();
        r.setAtiva(a != null && Boolean.TRUE.equals(a.getAtiva()));
        if (a != null) {
            r.setMensagem(a.getMensagem());
            r.setInicio(a.getInicio());
            r.setFim(a.getFim());
        }
        return r;
    }

    @Transactional(rollbackFor = Exception.class)
    public void salvarAusencia(ChatVOs.Ausencia req, Long userId) {
        String mensagem = req.getMensagem() == null ? "" : req.getMensagem().strip();
        if (Boolean.TRUE.equals(req.getAtiva()) && mensagem.isEmpty()) {
            throw exception(MENSAGEM_INVALIDA, "Escreva a mensagem da resposta automática");
        }
        if (req.getInicio() != null && req.getFim() != null && req.getFim().isBefore(req.getInicio())) {
            throw exception(MENSAGEM_INVALIDA, "A data final vem antes da inicial");
        }
        ChatAusenciaDO a = chatAusenciaMapper.selectOne(ChatAusenciaDO::getUserId, userId);
        ChatAusenciaDO novo = ChatAusenciaDO.builder().userId(userId).ativa(req.getAtiva()).mensagem(mensagem)
                .inicio(req.getInicio()).fim(req.getFim()).build();
        if (a == null) {
            chatAusenciaMapper.insert(novo);
        } else {
            novo.setId(a.getId());
            chatAusenciaMapper.updateById(novo);
        }
    }

    /**
     * Só em conversa direta, e no máximo uma vez a cada 24 h por conversa, para não encher a conversa de quem manda várias
     * mensagens. Resposta automática não dispara outra: dois ausentes não ficam se respondendo.
     */
    private void responderAusente(ChatConversaDO c, Long remetente) {
        if (!ChatConversaDO.DIRETA.equals(c.getTipo())) {
            return;
        }
        Long outro = membrosIds(c.getId()).stream().filter(u -> !u.equals(remetente)).findFirst().orElse(null);
        ChatAusenciaDO a = outro == null ? null : chatAusenciaMapper.selectOne(ChatAusenciaDO::getUserId, outro);
        if (a == null || !ChatRegras.ausenciaVale(a.getAtiva(), a.getInicio(), a.getFim(), LocalDate.now())) {
            return;
        }
        boolean recente = chatMensagemMapper.selectCount(new LambdaQueryWrapperX<ChatMensagemDO>().eq(ChatMensagemDO::getConversaId, c.getId())
                .eq(ChatMensagemDO::getRemetenteId, outro).eq(ChatMensagemDO::getTipo, ChatMensagemDO.AUTO)
                .gt(ChatMensagemDO::getCreateTime, LocalDateTime.now().minusHours(24))) > 0;
        if (recente) {
            return;
        }
        ChatMensagemDO m = gravar(c, outro, ChatMensagemDO.AUTO, a.getMensagem(), null, List.of(), null);
        eventos.publishEvent(new ChatTempoReal.Evento("chat-mensagem", converterMensagens(List.of(m)).get(0), membrosIds(c.getId())));
    }

    // ------------------------------------------------------------------ conversas

    public List<ChatVOs.ConversaResp> conversas(Long userId) {
        List<ChatParticipanteDO> meus = chatParticipanteMapper.selectList(ChatParticipanteDO::getUserId, userId);
        if (meus.isEmpty()) {
            return List.of();
        }
        List<ChatConversaDO> cs = chatConversaMapper.selectByIds(meus.stream().map(ChatParticipanteDO::getConversaId).toList());
        // fixadas no topo; dentro de cada parte, a mais recente primeiro
        return converter(cs, meus, userId, false).stream()
                .sorted(Comparator.comparing((ChatVOs.ConversaResp c) -> !Boolean.TRUE.equals(c.getFixada()))
                        .thenComparing(Comparator.comparing((ChatVOs.ConversaResp c) -> c.getUltimaMensagemEm() == null
                                ? LocalDateTime.MIN : c.getUltimaMensagemEm()).reversed()))
                .toList();
    }

    /** Silenciar e fixar valem só para quem pediu; as outras abas da pessoa atualizam a lista. */
    @Transactional(rollbackFor = Exception.class)
    public void preferencia(ChatVOs.PreferenciaReq req, Long userId) {
        ChatParticipanteDO eu = participacao(req.getConversaId(), userId);
        if (req.getSilenciada() == null && req.getFixada() == null) {
            return;
        }
        chatParticipanteMapper.updateById(ChatParticipanteDO.builder().id(eu.getId()).silenciada(req.getSilenciada())
                .fixada(req.getFixada()).build());
        eventos.publishEvent(new ChatTempoReal.Evento("chat-conversa", Map.of("conversaId", req.getConversaId()), List.of(userId)));
    }

    /** "Fulano está digitando…": só o aviso em tempo real, nada vai para o banco. */
    public void digitando(Long conversaId, Long userId) {
        participacao(conversaId, userId);
        Set<Long> outros = membrosIds(conversaId);
        outros.remove(userId);
        if (!outros.isEmpty()) {
            eventos.publishEvent(new ChatTempoReal.Evento("chat-digitando",
                    Map.of("conversaId", conversaId, "userId", userId, "nome", nome(userId)), outros));
        }
    }

    public ChatVOs.ConversaResp conversa(Long conversaId, Long userId) {
        ChatParticipanteDO p = participacao(conversaId, userId);
        return converter(List.of(chatConversaMapper.selectById(conversaId)), List.of(p), userId, true).get(0);
    }

    public long totalNaoLidas(Long userId) {
        return chatParticipanteMapper.totalNaoLidas(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long abrirDireta(Long outroId, Long userId) {
        if (outroId.equals(userId)) {
            throw exception(GRUPO_INVALIDO, "Escolha outra pessoa");
        }
        pessoaAtiva(outroId);
        String chave = ChatRegras.parChave(userId, outroId);
        ChatConversaDO c = chatConversaMapper.selectOne(ChatConversaDO::getParChave, chave);
        if (c != null) {
            return c.getId();
        }
        c = ChatConversaDO.builder().tipo(ChatConversaDO.DIRETA).parChave(chave).ultimaSeq(0L).criadoPor(userId).build();
        try {
            chatConversaMapper.insert(c);
        } catch (DuplicateKeyException e) {
            // os dois abriram ao mesmo tempo: fica a do outro; o erro desfaz esta transação e a tela tenta de novo
            throw exception(GRUPO_INVALIDO, "Tente de novo");
        }
        incluir(c.getId(), userId, ChatParticipanteDO.MEMBRO, 0L);
        incluir(c.getId(), outroId, ChatParticipanteDO.MEMBRO, 0L);
        return c.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long criarGrupo(ChatVOs.GrupoReq req, Long userId) {
        Set<Long> membros = new LinkedHashSet<>(req.getMembros());
        membros.remove(userId);
        if (membros.isEmpty()) {
            throw exception(GRUPO_INVALIDO, "Escolha ao menos uma outra pessoa");
        }
        if (membros.size() + 1 > ChatRegras.MAX_MEMBROS) {
            throw exception(GRUPO_INVALIDO, "O grupo pode ter até " + ChatRegras.MAX_MEMBROS + " pessoas");
        }
        membros.forEach(this::pessoaAtiva);
        ChatConversaDO c = ChatConversaDO.builder().tipo(ChatConversaDO.GRUPO).nome(req.getNome().trim()).ultimaSeq(0L).criadoPor(userId).build();
        chatConversaMapper.insert(c);
        incluir(c.getId(), userId, ChatParticipanteDO.ADMIN, 0L);
        membros.forEach(m -> incluir(c.getId(), m, ChatParticipanteDO.MEMBRO, 0L));
        sistema(c.getId(), userId, nome(userId) + " criou o grupo");
        avisarConversa(c.getId(), null);
        return c.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void renomear(ChatVOs.RenomearReq req, Long userId) {
        ChatConversaDO c = grupoComoAdmin(req.getConversaId(), userId);
        chatConversaMapper.updateById(ChatConversaDO.builder().id(c.getId()).nome(req.getNome().trim()).build());
        sistema(c.getId(), userId, nome(userId) + " renomeou o grupo para " + req.getNome().trim());
        avisarConversa(c.getId(), null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adicionar(ChatVOs.MembrosReq req, Long userId) {
        ChatConversaDO c = grupoComoAdmin(req.getConversaId(), userId);
        Set<Long> atuais = membrosIds(c.getId());
        Set<Long> novos = new LinkedHashSet<>(req.getUserIds());
        novos.removeAll(atuais);
        if (atuais.size() + novos.size() > ChatRegras.MAX_MEMBROS) {
            throw exception(GRUPO_INVALIDO, "O grupo pode ter até " + ChatRegras.MAX_MEMBROS + " pessoas");
        }
        for (Long m : novos) {
            pessoaAtiva(m);
            // quem entra depois não lê o que foi dito antes
            incluir(c.getId(), m, ChatParticipanteDO.MEMBRO, chatConversaMapper.selectById(c.getId()).getUltimaSeq());
            sistema(c.getId(), userId, nome(userId) + " adicionou " + nome(m));
        }
        avisarConversa(c.getId(), null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void remover(Long conversaId, Long alvo, Long userId) {
        grupoComoAdmin(conversaId, userId);
        if (alvo.equals(userId)) {
            throw exception(GRUPO_INVALIDO, "Para sair, use a opção de sair do grupo");
        }
        ChatParticipanteDO p = participacao(conversaId, alvo);
        chatParticipanteMapper.deleteById(p.getId());
        sistema(conversaId, userId, nome(userId) + " removeu " + nome(alvo));
        avisarConversa(conversaId, List.of(alvo));
    }

    @Transactional(rollbackFor = Exception.class)
    public void sair(Long conversaId, Long userId) {
        ChatParticipanteDO eu = participacao(conversaId, userId);
        ChatConversaDO c = chatConversaMapper.selectById(conversaId);
        if (!ChatConversaDO.GRUPO.equals(c.getTipo())) {
            throw exception(GRUPO_INVALIDO, "Só é possível sair de grupos");
        }
        chatParticipanteMapper.deleteById(eu.getId());
        List<ChatParticipanteDO> resto = chatParticipanteMapper.selectList(ChatParticipanteDO::getConversaId, conversaId);
        // grupo não fica sem administrador: assume quem está há mais tempo
        if (!resto.isEmpty() && resto.stream().noneMatch(p -> ChatParticipanteDO.ADMIN.equals(p.getPapel()))) {
            ChatParticipanteDO novo = resto.stream().min(Comparator.comparing(ChatParticipanteDO::getId)).get();
            chatParticipanteMapper.updateById(ChatParticipanteDO.builder().id(novo.getId()).papel(ChatParticipanteDO.ADMIN).build());
        }
        if (!resto.isEmpty()) {
            sistema(conversaId, userId, nome(userId) + " saiu do grupo");
        }
        avisarConversa(conversaId, List.of(userId));
    }

    // ------------------------------------------------------------------ mensagens

    public List<ChatVOs.MensagemResp> mensagens(Long conversaId, Long antesDe, Long depoisDe, Integer limite, Long userId) {
        ChatParticipanteDO p = participacao(conversaId, userId);
        int max = limite == null ? 50 : Math.max(1, Math.min(limite, LIMITE_PAGINA));
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ChatMensagemDO> q = new LambdaQueryWrapperX<ChatMensagemDO>().eq(ChatMensagemDO::getConversaId, conversaId)
                .gt(ChatMensagemDO::getSeq, p.getDesdeSeq());
        List<ChatMensagemDO> l;
        if (depoisDe != null) {
            // o que faltou depois de uma queda, do mais antigo para o mais novo
            l = chatMensagemMapper.selectList(q.gt(ChatMensagemDO::getSeq, depoisDe).orderByAsc(ChatMensagemDO::getSeq).last("LIMIT " + max));
        } else {
            if (antesDe != null) {
                q.lt(ChatMensagemDO::getSeq, antesDe);
            }
            l = new ArrayList<>(chatMensagemMapper.selectList(q.orderByDesc(ChatMensagemDO::getSeq).last("LIMIT " + max)));
            Collections.reverse(l);
        }
        return converterMensagens(l);
    }

    @Transactional(rollbackFor = Exception.class)
    public ChatVOs.MensagemResp enviar(ChatVOs.EnviarReq req, Long userId) {
        ChatParticipanteDO eu = participacao(req.getConversaId(), userId);
        String texto = req.getConteudo() == null ? "" : req.getConteudo().strip();
        if (texto.length() > ChatRegras.MAX_TEXTO) {
            throw exception(MENSAGEM_INVALIDA, "Mensagem longa demais (máximo " + ChatRegras.MAX_TEXTO + " caracteres)");
        }
        if (texto.isEmpty() && req.getAnexoIds().isEmpty()) {
            throw exception(MENSAGEM_INVALIDA, "Escreva uma mensagem ou anexe um arquivo");
        }
        // a trava vem antes da checagem: duas tentativas da mesma mensagem não passam juntas
        ChatConversaDO c = chatConversaMapper.selectByIdParaAtualizar(req.getConversaId());
        ChatMensagemDO repetida = chatMensagemMapper.selectOne(new LambdaQueryWrapperX<ChatMensagemDO>().eq(ChatMensagemDO::getConversaId, c.getId())
                .eq(ChatMensagemDO::getRemetenteId, userId).eq(ChatMensagemDO::getClienteId, req.getClienteId()));
        if (repetida != null) {
            return converterMensagens(List.of(repetida)).get(0);
        }
        Set<Long> membros = membrosIds(c.getId());
        exigirDestinatarioAtivo(c, membros, userId);
        Long resposta = req.getRespostaId();
        if (resposta != null) {
            ChatMensagemDO r = chatMensagemMapper.selectById(resposta);
            if (r == null || !r.getConversaId().equals(c.getId()) || r.getSeq() <= eu.getDesdeSeq()) {
                throw exception(MENSAGEM_NAO_EXISTE);
            }
        }
        ChatMensagemDO m = gravar(c, userId, ChatMensagemDO.TEXTO, texto, resposta, mencoesValidas(req.getMencoes(), membros), req.getClienteId());
        vincularAnexos(req.getAnexoIds(), c.getId(), m.getId(), userId);
        chatParticipanteMapper.marcarLida(c.getId(), userId, m.getSeq());
        ChatVOs.MensagemResp resp = converterMensagens(List.of(m)).get(0);
        eventos.publishEvent(new ChatTempoReal.Evento("chat-mensagem", resp, membros));
        responderAusente(c, userId);
        return resp;
    }

    /** Conversa direta com pessoa desativada: a mensagem ficaria sem ninguém para ler. */
    private void exigirDestinatarioAtivo(ChatConversaDO c, Set<Long> membros, Long userId) {
        if (ChatConversaDO.DIRETA.equals(c.getTipo())) {
            for (Long outro : membros) {
                if (!outro.equals(userId) && !ativa(outro)) {
                    throw exception(MENSAGEM_INVALIDA, "Esta pessoa foi desativada no sistema e não recebe mais mensagens");
                }
            }
        }
    }

    /**
     * Encaminha uma mensagem que a pessoa pode ver para outras conversas dela: o texto e os anexos (ainda não
     * expirados) são copiados, e a nova mensagem sai marcada como encaminhada. O arquivo é copiado também, para a
     * limpeza de anexos de uma conversa não apagar o da outra.
     *
     * @return em quantas conversas entrou
     */
    @Transactional(rollbackFor = Exception.class)
    public int encaminhar(ChatVOs.EncaminharReq req, Long userId) throws IOException {
        ChatMensagemDO o = chatMensagemMapper.selectById(req.getMensagemId());
        if (o == null || o.getApagadaEm() != null || !ChatMensagemDO.TEXTO.equals(o.getTipo())) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        ChatParticipanteDO eu = participacao(o.getConversaId(), userId);
        if (o.getSeq() <= eu.getDesdeSeq()) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        Path pasta = Path.of(pastaArquivos);
        List<ChatAnexoDO> anexos = chatAnexoMapper.selectList(new LambdaQueryWrapperX<ChatAnexoDO>().eq(ChatAnexoDO::getMensagemId, o.getId())
                .orderByAsc(ChatAnexoDO::getId)).stream().filter(a -> a.getExpiradoEm() == null && Files.exists(pasta.resolve(a.getCaminho()))).toList();
        String texto = Objects.toString(o.getConteudo(), "");
        if (texto.isBlank() && anexos.isEmpty()) {
            throw exception(MENSAGEM_INVALIDA, "Os anexos desta mensagem expiraram: não há o que encaminhar");
        }
        int n = 0;
        for (Long destino : new LinkedHashSet<>(req.getConversaIds())) {
            participacao(destino, userId);
            ChatConversaDO c = chatConversaMapper.selectByIdParaAtualizar(destino);
            Set<Long> membros = membrosIds(destino);
            exigirDestinatarioAtivo(c, membros, userId);
            ChatMensagemDO m = gravar(c, userId, ChatMensagemDO.TEXTO, texto, null, List.of(), null);
            chatMensagemMapper.updateById(ChatMensagemDO.builder().id(m.getId()).encaminhada(true).build());
            m.setEncaminhada(true);
            LocalDate hoje = LocalDate.now();
            for (ChatAnexoDO a : anexos) {
                String caminho = hoje.getYear() + "/" + String.format("%02d", hoje.getMonthValue()) + "/" + UUID.randomUUID();
                Path copia = pasta.resolve(caminho);
                Files.createDirectories(copia.getParent());
                Files.copy(pasta.resolve(a.getCaminho()), copia);
                chatAnexoMapper.insert(ChatAnexoDO.builder().conversaId(destino).mensagemId(m.getId()).nome(a.getNome()).tipoMime(a.getTipoMime())
                        .tamanho(a.getTamanho()).caminho(caminho).imagem(a.getImagem()).enviadoPor(userId).build());
            }
            chatParticipanteMapper.marcarLida(destino, userId, m.getSeq());
            eventos.publishEvent(new ChatTempoReal.Evento("chat-mensagem", converterMensagens(List.of(m)).get(0), membros));
            responderAusente(c, userId);
            n++;
        }
        return n;
    }

    /** Anexos já trocados na conversa (os que a pessoa pode ver), do mais novo para o mais antigo. */
    public List<ChatVOs.AnexoDaConversa> anexosDaConversa(Long conversaId, Long userId) {
        ChatParticipanteDO p = participacao(conversaId, userId);
        List<ChatAnexoDO> l = chatAnexoMapper.selectList(new LambdaQueryWrapperX<ChatAnexoDO>().eq(ChatAnexoDO::getConversaId, conversaId)
                .isNotNull(ChatAnexoDO::getMensagemId).orderByDesc(ChatAnexoDO::getId).last("LIMIT " + LIMITE_ANEXOS));
        if (l.isEmpty()) {
            return List.of();
        }
        Map<Long, ChatMensagemDO> ms = chatMensagemMapper.selectByIds(l.stream().map(ChatAnexoDO::getMensagemId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(ChatMensagemDO::getId, Function.identity()));
        Map<Long, AdminUserDO> us = usuarios(ms.values().stream().map(ChatMensagemDO::getRemetenteId).collect(Collectors.toSet()));
        List<ChatVOs.AnexoDaConversa> r = new ArrayList<>();
        for (ChatAnexoDO a : l) {
            ChatMensagemDO m = ms.get(a.getMensagemId());
            if (m == null || m.getApagadaEm() != null || m.getSeq() <= p.getDesdeSeq()) {
                continue;
            }
            ChatVOs.AnexoDaConversa x = new ChatVOs.AnexoDaConversa();
            x.setAnexo(anexoResp(a));
            x.setSeq(m.getSeq());
            AdminUserDO u = us.get(m.getRemetenteId());
            x.setRemetente(u == null ? "Pessoa removida" : u.getNickname());
            x.setEnviadoEm(m.getCreateTime());
            r.add(x);
        }
        return r;
    }

    @Transactional(rollbackFor = Exception.class)
    public void editar(ChatVOs.EditarReq req, Long userId) {
        ChatMensagemDO m = mensagemDoAutor(req.getMensagemId(), userId);
        String texto = req.getConteudo().strip();
        if (texto.isEmpty() || texto.length() > ChatRegras.MAX_TEXTO) {
            throw exception(MENSAGEM_INVALIDA, "Mensagem vazia ou longa demais");
        }
        chatHistoricoMapper.insert(ChatMensagemHistoricoDO.builder().mensagemId(m.getId()).acao("editada").conteudo(m.getConteudo())
                .userId(userId).quando(LocalDateTime.now()).build());
        Set<Long> membros = membrosIds(m.getConversaId());
        chatMensagemMapper.updateById(ChatMensagemDO.builder().id(m.getId()).conteudo(texto).editadaEm(LocalDateTime.now())
                .mencoes(Optional.ofNullable(ChatRegras.juntar(mencoesValidas(req.getMencoes(), membros))).orElse("")).build());
        eventos.publishEvent(new ChatTempoReal.Evento("chat-atualizada",
                converterMensagens(List.of(chatMensagemMapper.selectById(m.getId()))).get(0), membros));
    }

    /** Some para todos, mas o texto fica no histórico. O administrador do grupo também pode apagar. */
    @Transactional(rollbackFor = Exception.class)
    public void apagar(Long mensagemId, Long userId) {
        ChatMensagemDO m = chatMensagemMapper.selectById(mensagemId);
        if (m == null || !ChatMensagemDO.TEXTO.equals(m.getTipo()) || m.getApagadaEm() != null) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        ChatParticipanteDO eu = participacao(m.getConversaId(), userId);
        if (m.getSeq() <= eu.getDesdeSeq() || !(m.getRemetenteId().equals(userId) || ChatParticipanteDO.ADMIN.equals(eu.getPapel()))) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        chatHistoricoMapper.insert(ChatMensagemHistoricoDO.builder().mensagemId(m.getId()).acao("apagada").conteudo(m.getConteudo())
                .userId(userId).quando(LocalDateTime.now()).build());
        chatMensagemMapper.updateById(ChatMensagemDO.builder().id(m.getId()).apagadaEm(LocalDateTime.now()).build());
        eventos.publishEvent(new ChatTempoReal.Evento("chat-atualizada",
                converterMensagens(List.of(chatMensagemMapper.selectById(m.getId()))).get(0), membrosIds(m.getConversaId())));
    }

    @Transactional(rollbackFor = Exception.class)
    public void marcarLida(ChatVOs.LidaReq req, Long userId) {
        participacao(req.getConversaId(), userId);
        ChatConversaDO c = chatConversaMapper.selectById(req.getConversaId());
        // não deixa marcar além do que existe, para não esconder a próxima mensagem
        long seq = Math.min(req.getSeq(), c.getUltimaSeq());
        chatParticipanteMapper.marcarLida(c.getId(), userId, seq);
        // as outras abas da mesma pessoa zeram o contador; os outros membros atualizam o "visto por"
        eventos.publishEvent(new ChatTempoReal.Evento("chat-lida", Map.of("conversaId", c.getId(), "seq", seq, "userId", userId),
                membrosIds(c.getId())));
    }

    /** Põe a reação, ou tira se a pessoa já tinha reagido com o mesmo emoji. */
    @Transactional(rollbackFor = Exception.class)
    public void reagir(ChatVOs.ReagirReq req, Long userId) {
        if (!ChatRegras.reacaoValida(req.getEmoji())) {
            throw exception(MENSAGEM_INVALIDA, "Reação não aceita");
        }
        ChatMensagemDO m = chatMensagemMapper.selectById(req.getMensagemId());
        if (m == null || !ChatMensagemDO.TEXTO.equals(m.getTipo()) || m.getApagadaEm() != null) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        ChatParticipanteDO eu = participacao(m.getConversaId(), userId);
        if (m.getSeq() <= eu.getDesdeSeq()) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        if (chatReacaoMapper.tirar(m.getId(), userId, req.getEmoji()) == 0) {
            try {
                chatReacaoMapper.insert(ChatReacaoDO.builder().mensagemId(m.getId()).userId(userId).emoji(req.getEmoji()).build());
            } catch (DuplicateKeyException ignorado) {
                // duplo clique: a outra chamada já pôs
            }
        }
        eventos.publishEvent(new ChatTempoReal.Evento("chat-atualizada", converterMensagens(List.of(m)).get(0),
                membrosIds(m.getConversaId())));
    }

    public List<ChatVOs.Achado> buscar(String texto, Long conversaId, Long userId) {
        String t = texto == null ? "" : texto.trim();
        if (t.length() < 2) {
            return List.of();
        }
        List<ChatMensagemDO> l = chatMensagemMapper.buscar(userId, conversaId, t, "%" + escaparLike(t) + "%");
        Map<Long, ChatVOs.MensagemResp> resp = converterMensagens(l).stream().collect(Collectors.toMap(ChatVOs.MensagemResp::getId, Function.identity()));
        Map<Long, ChatVOs.ConversaResp> conv = l.isEmpty() ? Map.of() : conversas(userId).stream()
                .collect(Collectors.toMap(ChatVOs.ConversaResp::getId, Function.identity()));
        return l.stream().map(m -> {
            ChatVOs.Achado a = new ChatVOs.Achado();
            a.setMensagem(resp.get(m.getId()));
            ChatVOs.ConversaResp c = conv.get(m.getConversaId());
            a.setConversa(c == null ? "" : c.getNome());
            return a;
        }).toList();
    }

    // ------------------------------------------------------------------ anexos

    /** Regras de anexo em vigor, para a tela esconder o clipe e avisar do tamanho antes de enviar. */
    public ChatVOs.Config config() {
        ChatVOs.Config c = new ChatVOs.Config();
        int mb = anexoMaxMb();
        c.setAnexosLigados(mb > 0);
        c.setAnexoMaxMb(mb);
        c.setAnexosHoras(retencao.valor(RetencaoService.CHAT_ANEXOS_HORAS));
        return c;
    }

    /** 0 = anexos desligados; nunca acima do teto do servidor ({@link ChatRegras#MAX_ANEXO}). */
    private int anexoMaxMb() {
        return Math.min(retencao.valor(RetencaoService.CHAT_ANEXO_MB), (int) (ChatRegras.MAX_ANEXO / (1024 * 1024)));
    }

    @Transactional(rollbackFor = Exception.class)
    public ChatVOs.AnexoResp anexar(Long conversaId, MultipartFile arquivo, Long userId) throws IOException {
        participacao(conversaId, userId);
        String nome = ChatRegras.nomeSeguro(arquivo.getOriginalFilename());
        if (arquivo.isEmpty() || nome.isEmpty()) {
            throw exception(ANEXO_INVALIDO, "Arquivo vazio");
        }
        int maxMb = anexoMaxMb();
        if (maxMb <= 0) {
            throw exception(ANEXO_INVALIDO, "O envio de arquivos no chat está desligado");
        }
        if (arquivo.getSize() > maxMb * 1024L * 1024L) {
            throw exception(ANEXO_INVALIDO, "Arquivo grande demais (máximo " + maxMb + " MB)");
        }
        if (!ChatRegras.extensaoPermitida(nome)) {
            throw exception(ANEXO_INVALIDO, "Esse tipo de arquivo não é aceito no chat");
        }
        byte[] conteudo = arquivo.getBytes();
        if (!ChatRegras.conteudoCombina(nome, conteudo)) {
            throw exception(ANEXO_INVALIDO, "O conteúdo do arquivo não combina com a extensão");
        }
        LocalDate hoje = LocalDate.now();
        String caminho = hoje.getYear() + "/" + String.format("%02d", hoje.getMonthValue()) + "/" + UUID.randomUUID();
        Path destino = Path.of(pastaArquivos).resolve(caminho);
        Files.createDirectories(destino.getParent());
        Files.write(destino, conteudo);
        ChatAnexoDO a = ChatAnexoDO.builder().conversaId(conversaId).nome(nome).tipoMime(ChatRegras.mime(nome)).tamanho(arquivo.getSize())
                .caminho(caminho).imagem(ChatRegras.imagem(nome)).enviadoPor(userId).build();
        chatAnexoMapper.insert(a);
        return anexoResp(a);
    }

    public record Baixa(String nome, String tipoMime, Path arquivo) {
    }

    public Baixa baixar(Long anexoId, Long userId) {
        ChatAnexoDO a = chatAnexoMapper.selectById(anexoId);
        if (a == null) {
            throw exception(ANEXO_NAO_EXISTE);
        }
        ChatParticipanteDO p;
        try {
            p = participacao(a.getConversaId(), userId);
        } catch (RuntimeException e) {
            throw exception(ANEXO_NAO_EXISTE);
        }
        if (a.getMensagemId() == null) {
            if (!a.getEnviadoPor().equals(userId)) {
                throw exception(ANEXO_NAO_EXISTE);
            }
        } else {
            ChatMensagemDO m = chatMensagemMapper.selectById(a.getMensagemId());
            if (m == null || m.getApagadaEm() != null || m.getSeq() <= p.getDesdeSeq()) {
                throw exception(ANEXO_NAO_EXISTE);
            }
        }
        if (a.getExpiradoEm() != null) {
            throw exception(ANEXO_INVALIDO, "Esse anexo expirou e foi apagado para liberar espaço");
        }
        Path arquivo = Path.of(pastaArquivos).resolve(a.getCaminho());
        if (!Files.exists(arquivo)) {
            throw exception(ANEXO_NAO_EXISTE);
        }
        return new Baixa(a.getNome(), a.getTipoMime(), arquivo);
    }

    // ------------------------------------------------------------------ internos

    private ChatParticipanteDO participacao(Long conversaId, Long userId) {
        ChatParticipanteDO p = chatParticipanteMapper.selectOne(ChatParticipanteDO::getConversaId, conversaId, ChatParticipanteDO::getUserId, userId);
        if (p == null) {
            throw exception(CONVERSA_NAO_EXISTE);
        }
        return p;
    }

    private ChatConversaDO grupoComoAdmin(Long conversaId, Long userId) {
        ChatParticipanteDO p = participacao(conversaId, userId);
        ChatConversaDO c = chatConversaMapper.selectById(conversaId);
        if (!ChatConversaDO.GRUPO.equals(c.getTipo()) || !ChatParticipanteDO.ADMIN.equals(p.getPapel())) {
            throw exception(SO_ADMIN_DO_GRUPO);
        }
        return c;
    }

    private ChatMensagemDO mensagemDoAutor(Long id, Long userId) {
        ChatMensagemDO m = chatMensagemMapper.selectById(id);
        if (m == null || !m.getRemetenteId().equals(userId) || m.getApagadaEm() != null || !ChatMensagemDO.TEXTO.equals(m.getTipo())) {
            throw exception(MENSAGEM_NAO_EXISTE);
        }
        participacao(m.getConversaId(), userId);
        return m;
    }

    private void incluir(Long conversaId, Long userId, String papel, Long desde) {
        chatParticipanteMapper.insert(ChatParticipanteDO.builder().conversaId(conversaId).userId(userId).papel(papel)
                .ultimaLidaSeq(desde).desdeSeq(desde).build());
    }

    private Set<Long> membrosIds(Long conversaId) {
        return chatParticipanteMapper.selectList(ChatParticipanteDO::getConversaId, conversaId).stream().map(ChatParticipanteDO::getUserId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<Long> mencoesValidas(List<Long> pedidas, Set<Long> membros) {
        return pedidas == null ? List.of() : pedidas.stream().filter(membros::contains).distinct().toList();
    }

    /** Número sequencial sob a trava da conversa. Quem chama precisa estar numa transação. */
    private ChatMensagemDO gravar(ChatConversaDO c, Long remetente, String tipo, String texto, Long resposta, List<Long> mencoes, String clienteId) {
        long seq = c.getUltimaSeq() + 1;
        LocalDateTime agora = LocalDateTime.now();
        ChatMensagemDO m = ChatMensagemDO.builder().conversaId(c.getId()).seq(seq).remetenteId(remetente).tipo(tipo).conteudo(texto)
                .respostaId(resposta).mencoes(ChatRegras.juntar(mencoes)).clienteId(clienteId).build();
        chatMensagemMapper.insert(m);
        chatConversaMapper.updateById(ChatConversaDO.builder().id(c.getId()).ultimaSeq(seq).ultimaMensagemEm(agora).build());
        c.setUltimaSeq(seq);
        c.setUltimaMensagemEm(agora);
        return m;
    }

    private void sistema(Long conversaId, Long autor, String texto) {
        ChatConversaDO c = chatConversaMapper.selectByIdParaAtualizar(conversaId);
        ChatMensagemDO m = gravar(c, autor, ChatMensagemDO.SISTEMA, texto, null, List.of(), null);
        chatParticipanteMapper.marcarLida(conversaId, autor, m.getSeq());
        eventos.publishEvent(new ChatTempoReal.Evento("chat-mensagem", converterMensagens(List.of(m)).get(0), membrosIds(conversaId)));
    }

    private void vincularAnexos(List<Long> ids, Long conversaId, Long mensagemId, Long userId) {
        for (Long id : new LinkedHashSet<>(ids)) {
            ChatAnexoDO a = chatAnexoMapper.selectById(id);
            // só o que a própria pessoa subiu nesta conversa e ainda não foi usado
            if (a == null || !a.getEnviadoPor().equals(userId) || !a.getConversaId().equals(conversaId) || a.getMensagemId() != null) {
                throw exception(ANEXO_NAO_EXISTE);
            }
            chatAnexoMapper.updateById(ChatAnexoDO.builder().id(id).mensagemId(mensagemId).build());
        }
    }

    private void avisarConversa(Long conversaId, List<Long> tambem) {
        Set<Long> destinos = membrosIds(conversaId);
        if (tambem != null) {
            destinos.addAll(tambem);
        }
        eventos.publishEvent(new ChatTempoReal.Evento("chat-conversa", Map.of("conversaId", conversaId), destinos));
    }

    private void pessoaAtiva(Long id) {
        if (!ativa(id)) {
            throw exception(GRUPO_INVALIDO, "Pessoa não encontrada ou desativada");
        }
    }

    private boolean ativa(Long id) {
        AdminUserDO u = adminUserMapper.selectById(id);
        return u != null && CommonStatusEnum.isEnable(u.getStatus());
    }

    private String nome(Long id) {
        AdminUserDO u = adminUserMapper.selectById(id);
        return u == null ? "Alguém" : u.getNickname();
    }

    /**
     * Pessoa → unidade (Monitoramento → Unidades e endereços) em que trabalha, achada pelo setor em que está lotada.
     * Quem está num setor fora de qualquer unidade fica sem: o departamento não aparece no lugar da unidade.
     */
    private Map<Long, String> unidades(Collection<AdminUserDO> us) {
        Map<Long, String> porSetor = unidadeDoSetorService.nomeDaUnidade(us.stream().map(AdminUserDO::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, String> r = new HashMap<>();
        us.forEach(u -> {
            String n = u.getDeptId() == null ? null : porSetor.get(u.getDeptId());
            if (n != null) {
                r.put(u.getId(), n);
            }
        });
        return r;
    }

    private Map<Long, AdminUserDO> usuarios(Collection<Long> ids) {
        return ids.isEmpty() ? Map.of() : adminUserMapper.selectByIds(new HashSet<>(ids)).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, Function.identity()));
    }

    private List<ChatVOs.ConversaResp> converter(List<ChatConversaDO> cs, List<ChatParticipanteDO> meus, Long userId, boolean comMembros) {
        Map<Long, ChatParticipanteDO> minhas = meus.stream().collect(Collectors.toMap(ChatParticipanteDO::getConversaId, Function.identity()));
        List<Long> ids = cs.stream().map(ChatConversaDO::getId).toList();
        List<ChatParticipanteDO> todos = ids.isEmpty() ? List.of() : chatParticipanteMapper.selectList(new LambdaQueryWrapperX<ChatParticipanteDO>().in(ChatParticipanteDO::getConversaId, ids));
        Map<Long, List<ChatParticipanteDO>> porConversa = todos.stream().collect(Collectors.groupingBy(ChatParticipanteDO::getConversaId));
        // uma consulta só, em vez de uma por conversa: quem tem muitas conversas não paga caro para abrir a lista
        Map<Long, ChatMensagemDO> ultimas = new HashMap<>();
        List<ChatConversaDO> comMensagem = cs.stream().filter(c -> c.getUltimaSeq() > 0).toList();
        if (!comMensagem.isEmpty()) {
            chatMensagemMapper.selectList(new LambdaQueryWrapperX<ChatMensagemDO>().in(ChatMensagemDO::getConversaId, comMensagem.stream().map(ChatConversaDO::getId).toList())
                            .in(ChatMensagemDO::getSeq, comMensagem.stream().map(ChatConversaDO::getUltimaSeq).collect(Collectors.toSet())))
                    .forEach(m -> comMensagem.stream().filter(c -> c.getId().equals(m.getConversaId()) && c.getUltimaSeq().equals(m.getSeq()))
                            .findFirst().ifPresent(c -> ultimas.put(c.getId(), m)));
        }
        // última mensagem só com áudio aparece como mensagem de voz, não como "Anexo"
        List<Long> soAnexo = ultimas.values().stream().filter(m -> m.getApagadaEm() == null && m.getConteudo().isEmpty())
                .map(ChatMensagemDO::getId).toList();
        Set<Long> deVoz = soAnexo.isEmpty() ? Set.of() : chatAnexoMapper.selectList(new LambdaQueryWrapperX<ChatAnexoDO>()
                        .in(ChatAnexoDO::getMensagemId, soAnexo)).stream()
                .filter(a -> ChatRegras.audio(a.getNome())).map(ChatAnexoDO::getMensagemId).collect(Collectors.toSet());
        Set<Long> pessoas = todos.stream().map(ChatParticipanteDO::getUserId).collect(Collectors.toSet());
        Map<Long, AdminUserDO> us = usuarios(pessoas);
        Map<Long, Boolean> online = presencas(pessoas);
        Map<Long, Long> vistos = vistos(pessoas);
        Map<Long, String> unidades = unidades(us.values());
        Map<Long, ChatAusenciaDO> ausencias = chatAusenciaMapper.selectList(new LambdaQueryWrapperX<ChatAusenciaDO>()
                        .in(ChatAusenciaDO::getUserId, pessoas).eq(ChatAusenciaDO::getAtiva, true)).stream()
                .filter(a -> ChatRegras.ausenciaVale(a.getAtiva(), a.getInicio(), a.getFim(), LocalDate.now()))
                .collect(Collectors.toMap(ChatAusenciaDO::getUserId, Function.identity()));
        return cs.stream().map(c -> {
            ChatVOs.ConversaResp r = new ChatVOs.ConversaResp();
            ChatParticipanteDO eu = minhas.get(c.getId());
            r.setId(c.getId());
            r.setTipo(c.getTipo());
            r.setNome(c.getNome());
            r.setPapel(eu.getPapel());
            r.setSilenciada(Boolean.TRUE.equals(eu.getSilenciada()));
            r.setFixada(Boolean.TRUE.equals(eu.getFixada()));
            long base = Math.max(eu.getUltimaLidaSeq(), eu.getDesdeSeq());
            r.setNaoLidas(Math.max(0, c.getUltimaSeq() - base));
            r.setUltimaSeq(c.getUltimaSeq());
            r.setUltimaLidaSeq(eu.getUltimaLidaSeq());
            r.setDesdeSeq(eu.getDesdeSeq());
            r.setUltimaMensagemEm(c.getUltimaMensagemEm() != null ? c.getUltimaMensagemEm() : c.getCreateTime());
            List<ChatParticipanteDO> deles = porConversa.getOrDefault(c.getId(), List.of());
            if (ChatConversaDO.DIRETA.equals(c.getTipo())) {
                deles.stream().filter(p -> !p.getUserId().equals(userId)).findFirst().ifPresent(o -> {
                    AdminUserDO u = us.get(o.getUserId());
                    r.setOutroId(o.getUserId());
                    r.setUnidade(unidades.get(o.getUserId()));
                    r.setNome(u == null ? "Pessoa removida" : u.getNickname());
                    r.setAvatar(u == null ? null : u.getAvatar());
                    r.setOnline(Boolean.TRUE.equals(online.get(o.getUserId())));
                    r.setInativo(Boolean.FALSE.equals(online.get(o.getUserId())));
                    r.setVistoEm(vistos.get(o.getUserId()));
                    r.setDesativado(u == null || !CommonStatusEnum.isEnable(u.getStatus()));
                    ChatAusenciaDO aus = ausencias.get(o.getUserId());
                    r.setAusente(aus != null);
                    r.setAusenteAte(aus == null ? null : aus.getFim());
                });
            }
            ChatMensagemDO ult = ultimas.get(c.getId());
            // não mostra na lista a última mensagem de antes de a pessoa entrar
            if (ult != null && ult.getSeq() > eu.getDesdeSeq()) {
                r.setUltimoTexto(ult.getApagadaEm() != null ? "Mensagem apagada" : ult.getConteudo().isEmpty()
                        ? (deVoz.contains(ult.getId()) ? "🎤 Mensagem de voz" : "Anexo") : resumo(ult.getConteudo(), 80));
            }
            if (comMembros) {
                r.setMembros(deles.stream().map(p -> {
                    ChatVOs.Membro m = new ChatVOs.Membro();
                    AdminUserDO u = us.get(p.getUserId());
                    m.setId(p.getUserId());
                    m.setNome(u == null ? "Pessoa removida" : u.getNickname());
                    m.setAvatar(u == null ? null : u.getAvatar());
                    m.setPapel(p.getPapel());
                    m.setUnidade(unidades.get(p.getUserId()));
                    m.setOnline(Boolean.TRUE.equals(online.get(p.getUserId())));
                    m.setInativo(Boolean.FALSE.equals(online.get(p.getUserId())));
                    m.setVistoEm(vistos.get(p.getUserId()));
                    m.setUltimaLidaSeq(Math.max(p.getUltimaLidaSeq(), p.getDesdeSeq()));
                    return m;
                }).sorted(Comparator.comparing(ChatVOs.Membro::getNome)).toList());
            }
            return r;
        }).toList();
    }

    private List<ChatVOs.MensagemResp> converterMensagens(List<ChatMensagemDO> l) {
        if (l.isEmpty()) {
            return List.of();
        }
        List<Long> respostas = l.stream().map(ChatMensagemDO::getRespostaId).filter(Objects::nonNull).toList();
        Map<Long, ChatMensagemDO> citadas = respostas.isEmpty() ? Map.of() : chatMensagemMapper.selectByIds(respostas).stream()
                .collect(Collectors.toMap(ChatMensagemDO::getId, Function.identity()));
        Set<Long> pessoas = new HashSet<>();
        l.forEach(m -> {
            pessoas.add(m.getRemetenteId());
            pessoas.addAll(ChatRegras.separar(m.getMencoes()));
        });
        citadas.values().forEach(m -> pessoas.add(m.getRemetenteId()));
        Map<Long, List<ChatReacaoDO>> reacoes = chatReacaoMapper.selectList(new LambdaQueryWrapperX<ChatReacaoDO>()
                        .in(ChatReacaoDO::getMensagemId, l.stream().map(ChatMensagemDO::getId).toList()).orderByAsc(ChatReacaoDO::getId))
                .stream().collect(Collectors.groupingBy(ChatReacaoDO::getMensagemId));
        reacoes.values().forEach(rs -> rs.forEach(x -> pessoas.add(x.getUserId())));
        Map<Long, AdminUserDO> us = usuarios(pessoas);
        Map<Long, String> unidades = unidades(us.values());
        Map<Long, List<ChatAnexoDO>> anexos = chatAnexoMapper.selectList(new LambdaQueryWrapperX<ChatAnexoDO>().in(ChatAnexoDO::getMensagemId, l.stream().map(ChatMensagemDO::getId).toList()))
                .stream().collect(Collectors.groupingBy(ChatAnexoDO::getMensagemId));
        return l.stream().map(m -> {
            ChatVOs.MensagemResp r = new ChatVOs.MensagemResp();
            boolean apagada = m.getApagadaEm() != null;
            AdminUserDO u = us.get(m.getRemetenteId());
            r.setId(m.getId());
            r.setConversaId(m.getConversaId());
            r.setSeq(m.getSeq());
            r.setRemetenteId(m.getRemetenteId());
            r.setRemetente(u == null ? "Pessoa removida" : u.getNickname());
            r.setUnidade(unidades.get(m.getRemetenteId()));
            r.setAvatar(u == null ? null : u.getAvatar());
            r.setTipo(m.getTipo());
            r.setApagada(apagada);
            r.setEditada(m.getEditadaEm() != null);
            r.setClienteId(m.getClienteId());
            r.setEncaminhada(!apagada && Boolean.TRUE.equals(m.getEncaminhada()));
            r.setCriadaEm(m.getCreateTime() != null ? m.getCreateTime() : LocalDateTime.now());
            // o texto apagado nunca sai do servidor
            r.setConteudo(apagada ? null : m.getConteudo());
            r.setMencoes(apagada ? List.of() : ChatRegras.separar(m.getMencoes()).stream().map(id -> {
                ChatVOs.Pessoa p = new ChatVOs.Pessoa();
                AdminUserDO x = us.get(id);
                p.setId(id);
                p.setNome(x == null ? "" : x.getNickname());
                return p;
            }).toList());
            r.setAnexos(apagada ? List.of() : anexos.getOrDefault(m.getId(), List.of()).stream().map(ChatService::anexoResp).toList());
            // na ordem da lista fixa, para os botões não trocarem de lugar a cada reação
            Map<String, ChatVOs.Reacao> porEmoji = new LinkedHashMap<>();
            if (!apagada) {
                for (ChatReacaoDO x : reacoes.getOrDefault(m.getId(), List.of())) {
                    ChatVOs.Pessoa p = new ChatVOs.Pessoa();
                    AdminUserDO quem = us.get(x.getUserId());
                    p.setId(x.getUserId());
                    p.setNome(quem == null ? "Pessoa removida" : quem.getNickname());
                    porEmoji.computeIfAbsent(x.getEmoji(), e -> {
                        ChatVOs.Reacao nova = new ChatVOs.Reacao();
                        nova.setEmoji(e);
                        return nova;
                    }).getPessoas().add(p);
                }
            }
            r.setReacoes(porEmoji.values().stream()
                    .sorted(Comparator.comparingInt((ChatVOs.Reacao x) -> ChatRegras.REACOES.indexOf(x.getEmoji()))).toList());
            ChatMensagemDO c = m.getRespostaId() == null || apagada ? null : citadas.get(m.getRespostaId());
            if (c != null) {
                ChatVOs.Referencia ref = new ChatVOs.Referencia();
                AdminUserDO x = us.get(c.getRemetenteId());
                ref.setId(c.getId());
                ref.setRemetente(x == null ? "" : x.getNickname());
                ref.setTrecho(c.getApagadaEm() != null ? "Mensagem apagada" : c.getConteudo().isEmpty() ? "Anexo" : resumo(c.getConteudo(), 120));
                r.setResposta(ref);
            }
            return r;
        }).toList();
    }

    private static ChatVOs.AnexoResp anexoResp(ChatAnexoDO a) {
        ChatVOs.AnexoResp r = new ChatVOs.AnexoResp();
        r.setId(a.getId());
        r.setNome(a.getNome());
        r.setTamanho(a.getTamanho());
        r.setImagem(a.getImagem());
        r.setExpirado(a.getExpiradoEm() != null);
        return r;
    }

    private static String resumo(String s, int max) {
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }

    private static String escaparLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

}
