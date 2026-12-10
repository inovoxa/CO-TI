package cn.iocoder.yudao.module.assistente.service;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.assistente.controller.admin.vo.AnaliseChamadoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.service.AtivoService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ChamadoVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ItilVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SurtoVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoAtorDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.InteracaoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ItilVinculoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoAtorMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.InteracaoMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ItilVinculoMapper;
import cn.iocoder.yudao.module.itsm.dominio.HtmlSeguro;
import cn.iocoder.yudao.module.itsm.enums.AtorTipo;
import cn.iocoder.yudao.module.itsm.enums.ChamadoStatus;
import cn.iocoder.yudao.module.itsm.service.ChamadoService;
import cn.iocoder.yudao.module.itsm.service.KbService;
import cn.iocoder.yudao.module.itsm.service.SurtoService;
import cn.iocoder.yudao.module.monitoramento.controller.admin.vo.MonitorVOs;
import cn.iocoder.yudao.module.monitoramento.dal.dataobject.MonitorDO;
import cn.iocoder.yudao.module.monitoramento.dal.mysql.MonMonitorMapper;
import cn.iocoder.yudao.module.monitoramento.dominio.Estados;
import cn.iocoder.yudao.module.monitoramento.service.MonitorService;
import cn.iocoder.yudao.module.system.dal.dataobject.monitor.MonitorUnitDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.monitor.MonitorUnitMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.monitor.UnidadeDoSetorService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Painel "Assistente" do chamado: junta, na hora em que o técnico abre o chamado, o que já existe no CO-TI e ajuda a
 * atender (artigos da base, chamados parecidos já resolvidos, quem abriu, a máquina da pessoa, o monitoramento da
 * unidade e o problema em andamento). Nada é copiado para o chamado: tudo é lido do cadastro de origem.
 *
 * <p>Cada parte é independente: se uma falhar, as outras aparecem assim mesmo.
 */
@Slf4j
@Service
public class AnaliseChamadoService {

    static final int DIAS_PARECIDOS = 365;
    static final int DIAS_RECENTES = 30;
    static final int LIMITE_SOLUCAO = 280;
    /** Janela, antes da abertura, em que uma queda no monitoramento provavelmente é a causa */
    static final int HORAS_ANTES = 3;

    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private ChamadoService chamadoService;
    @Resource
    private ChamadoMapper chamadoMapper;
    @Resource
    private ChamadoAtorMapper chamadoAtorMapper;
    @Resource
    private InteracaoMapper interacaoMapper;
    @Resource
    private ItilVinculoMapper itilVinculoMapper;
    @Resource
    private KbService kbService;
    @Resource
    private SurtoService surtoService;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private UnidadeDoSetorService unidadeDoSetorService;
    @Resource
    private AtivoService ativoService;
    @Resource
    private MonitorUnitMapper monitorUnitMapper;
    @Resource
    private MonMonitorMapper monMonitorMapper;
    @Resource
    private MonitorService monitorService;

    public AnaliseChamadoVOs.Analise analisar(Long chamadoId, Long userId) {
        // confere o acesso como técnico (lança erro se o chamado não está no escopo de quem pede)
        ChamadoVOs.Resp c = chamadoService.obter(chamadoId, userId);
        AnaliseChamadoVOs.Analise a = new AnaliseChamadoVOs.Analise();
        a.setArtigos(parte("artigos", () -> artigos(c, userId), List.of()));
        a.setParecidos(parte("parecidos", () -> parecidos(c), List.of()));
        Long solicitanteId = c.getSolicitantes().stream().map(ChamadoVOs.Ator::getUserId).filter(Objects::nonNull)
                .findFirst().orElse(null);
        a.setSolicitante(solicitanteId == null ? null : parte("solicitante", () -> solicitante(c, solicitanteId), null));
        a.setEquipamentos(parte("equipamentos", () -> equipamentos(c, userId, solicitanteId), List.of()));
        if (permissionApi.hasAnyPermissions(userId, "monitoramento:monitor:query")) {
            a.setMonitoramento(parte("monitoramento", () -> monitoramento(c), List.of()));
        }
        if (solicitanteId != null) {
            a.setProblemas(parte("problemas", () -> problemas(c, solicitanteId), List.of()));
        }
        return a;
    }

    private static <T> T parte(String nome, Supplier<T> fn, T vazio) {
        try {
            return fn.get();
        } catch (Exception e) {
            log.warn("[analisar][{}: {}]", nome, e.getMessage());
            return vazio;
        }
    }

    // ======================================================================================= base de conhecimento

    private List<AnaliseChamadoVOs.Artigo> artigos(ChamadoVOs.Resp c, Long userId) {
        String descricao = HtmlSeguro.texto(c.getDescricao());
        String texto = c.getTitulo() + " " + (descricao.length() > 300 ? descricao.substring(0, 300) : descricao);
        // a busca da base acha por qualquer palavra; fica só o artigo que fala do assunto do chamado
        Set<String> assunto = ChamadosParecidos.raizes(texto);
        return kbService.sugestoes(texto, userId).stream()
                .filter(k -> ChamadosParecidos.raizes(k.getTitulo() + " " + Objects.toString(k.getResumo(), ""))
                        .stream().anyMatch(assunto::contains))
                .limit(3).map(k -> {
            AnaliseChamadoVOs.Artigo v = new AnaliseChamadoVOs.Artigo();
            v.setId(k.getId());
            v.setTitulo(k.getTitulo());
            v.setCategoria(k.getCategoria());
            return v;
        }).toList();
    }

    // ======================================================================================= parecidos resolvidos

    /** Busca com o escopo de quem pede (só aparecem chamados que a pessoa já poderia abrir). */
    private List<AnaliseChamadoVOs.Parecido> parecidos(ChamadoVOs.Resp c) {
        if (ChamadosParecidos.raizes(c.getTitulo()).isEmpty()) {
            return List.of();
        }
        List<ChamadoDO> resolvidos = chamadoMapper.selectList(new LambdaQueryWrapperX<ChamadoDO>()
                .select(ChamadoDO::getId, ChamadoDO::getTitulo, ChamadoDO::getCategoriaId, ChamadoDO::getSolucionadoEm)
                .in(ChamadoDO::getStatus, ChamadoStatus.SOLUCIONADO.getCodigo(), ChamadoStatus.FECHADO.getCodigo())
                .ne(ChamadoDO::getId, c.getId())
                .ge(ChamadoDO::getSolucionadoEm, LocalDateTime.now().minusDays(DIAS_PARECIDOS))
                .orderByDesc(ChamadoDO::getSolucionadoEm).last("LIMIT 5000"));
        List<ChamadosParecidos.Candidato> melhores = ChamadosParecidos.melhores(c.getTitulo(), c.getCategoriaId(),
                resolvidos.stream().map(x -> new ChamadosParecidos.Candidato(x.getId(), x.getTitulo(), x.getCategoriaId(),
                        x.getSolucionadoEm())).toList(), 3);
        if (melhores.isEmpty()) {
            return List.of();
        }
        // a última solução de cada um
        Map<Long, String> solucoes = new HashMap<>();
        interacaoMapper.selectList(new LambdaQueryWrapperX<InteracaoDO>()
                        .in(InteracaoDO::getChamadoId, melhores.stream().map(ChamadosParecidos.Candidato::id).toList())
                        .eq(InteracaoDO::getTipo, InteracaoDO.SOLUCAO).orderByAsc(InteracaoDO::getId))
                .forEach(i -> solucoes.put(i.getChamadoId(), i.getConteudo()));
        return melhores.stream().map(x -> {
            AnaliseChamadoVOs.Parecido v = new AnaliseChamadoVOs.Parecido();
            v.setId(x.id());
            v.setTitulo(x.titulo());
            v.setSolucionadoEm(x.solucionadoEm());
            String s = HtmlSeguro.texto(solucoes.get(x.id())).trim();
            v.setSolucao(s.length() > LIMITE_SOLUCAO ? s.substring(0, LIMITE_SOLUCAO - 1) + "…" : s);
            return v;
        }).toList();
    }

    // ======================================================================================= quem abriu

    private AnaliseChamadoVOs.Solicitante solicitante(ChamadoVOs.Resp c, Long solicitanteId) {
        AdminUserDO u = adminUserMapper.selectById(solicitanteId);
        if (u == null) {
            return null;
        }
        AnaliseChamadoVOs.Solicitante s = new AnaliseChamadoVOs.Solicitante();
        s.setId(u.getId());
        s.setNome(u.getNickname());
        s.setCelular(u.getMobile());
        s.setEmail(u.getEmail());
        if (u.getDeptId() != null) {
            s.setUnidade(unidadeDoSetorService.nomeDaUnidade(List.of(u.getDeptId())).get(u.getDeptId()));
        }
        List<Long> deles = chamadoAtorMapper.selectList(new LambdaQueryWrapperX<ChamadoAtorDO>()
                        .eq(ChamadoAtorDO::getTipo, AtorTipo.SOLICITANTE.getCodigo()).eq(ChamadoAtorDO::getUserId, solicitanteId))
                .stream().map(ChamadoAtorDO::getChamadoId).filter(id -> !id.equals(c.getId())).distinct().toList();
        if (!deles.isEmpty()) {
            chamadoMapper.selectList(new LambdaQueryWrapperX<ChamadoDO>().in(ChamadoDO::getId, deles)
                    .ge(ChamadoDO::getAbertoEm, LocalDateTime.now().minusDays(DIAS_RECENTES))
                    .orderByDesc(ChamadoDO::getAbertoEm).last("LIMIT 5")).forEach(x -> {
                AnaliseChamadoVOs.Recente r = new AnaliseChamadoVOs.Recente();
                r.setId(x.getId());
                r.setTitulo(x.getTitulo());
                r.setStatus(x.getStatus());
                r.setAbertoEm(x.getAbertoEm());
                s.getRecentes().add(r);
            });
        }
        return s;
    }

    // ======================================================================================= equipamentos

    private List<AnaliseChamadoVOs.Equipamento> equipamentos(ChamadoVOs.Resp c, Long userId, Long solicitanteId) {
        List<AtivoVOs.Resp> l = ativoService.doChamado(c.getId(), userId);
        if (l.isEmpty() && solicitanteId != null) {
            l = ativoService.doUsuario(solicitanteId);
        }
        return l.stream().limit(3).map(AnaliseChamadoService::equipamento).toList();
    }

    static AnaliseChamadoVOs.Equipamento equipamento(AtivoVOs.Resp x) {
        AnaliseChamadoVOs.Equipamento e = new AnaliseChamadoVOs.Equipamento();
        e.setId(x.getId());
        e.setNome(x.getNome());
        e.setTipo(x.getTipo());
        e.setSistema(x.getSoNome());
        e.setIp(x.getIp());
        e.setUltimoContato(x.getUltimoContato());
        if (Boolean.TRUE.equals(x.getSemContato())) {
            e.getAvisos().add("sem comunicação com o agente");
        }
        if (Boolean.TRUE.equals(x.getSoSemSuporte())) {
            e.getAvisos().add("sistema sem suporte");
        }
        if (Set.of("ocs", "glpi_agent").contains(x.getOrigem()) && (x.getAntivirus() == null || x.getAntivirus().isBlank())) {
            e.getAvisos().add("sem antivírus");
        }
        if (x.getDiscoTotalMb() != null && x.getDiscoTotalMb() > 0 && x.getDiscoLivreMb() != null
                && x.getDiscoLivreMb() * 10 < x.getDiscoTotalMb()) {
            e.getAvisos().add("disco com " + Math.round(100.0 * x.getDiscoLivreMb() / x.getDiscoTotalMb()) + "% livre");
        }
        return e;
    }

    // ======================================================================================= monitoramento

    /** Monitores da unidade do chamado fora do ar agora, ou que caíram nas horas antes da abertura. */
    private List<AnaliseChamadoVOs.Monitor> monitoramento(ChamadoVOs.Resp c) {
        if (c.getDeptId() == null) {
            return List.of();
        }
        Long unidade = unidadeDoSetorService.unidadeDe(List.of(c.getDeptId())).get(c.getDeptId());
        if (unidade == null) {
            return List.of();
        }
        List<Long> unidades = monitorUnitMapper.selectList(MonitorUnitDO::getDeptId, unidade).stream()
                .map(MonitorUnitDO::getId).toList();
        if (unidades.isEmpty()) {
            return List.of();
        }
        List<MonitorDO> monitores = monMonitorMapper.selectList(new LambdaQueryWrapperX<MonitorDO>()
                .in(MonitorDO::getUnidadeId, unidades).eq(MonitorDO::getAtivo, true));
        if (monitores.isEmpty()) {
            return List.of();
        }
        Map<Long, AnaliseChamadoVOs.Monitor> res = new LinkedHashMap<>();
        for (MonitorDO m : monitores) {
            if (Objects.equals(m.getEstado(), Estados.FORA) || Objects.equals(m.getEstado(), Estados.PENDENTE)) {
                res.put(m.getId(), monitor(m.getId(), m.getNome(), m.getEstado(), m.getEstadoDesde(), true, m.getUltimaMsg()));
            }
        }
        LocalDateTime abertura = c.getAbertoEm() == null ? LocalDateTime.now() : c.getAbertoEm();
        for (MonitorVOs.Evento e : monitorService.eventos(monitores, abertura.minusHours(HORAS_ANTES), 200)) {
            if (!Objects.equals(e.getEstado(), Estados.FORA) || e.getMomento().isAfter(abertura.plusMinutes(30))
                    || res.containsKey(e.getMonitorId())) {
                continue;
            }
            res.put(e.getMonitorId(), monitor(e.getMonitorId(), e.getMonitorNome(), e.getEstado(), e.getMomento(), false, e.getMsg()));
        }
        return res.values().stream().limit(8).toList();
    }

    private static AnaliseChamadoVOs.Monitor monitor(Long id, String nome, Integer estado, LocalDateTime momento, boolean agora,
                                                     String msg) {
        AnaliseChamadoVOs.Monitor v = new AnaliseChamadoVOs.Monitor();
        v.setId(id);
        v.setNome(nome);
        v.setEstado(Estados.nome(estado));
        v.setMomento(momento);
        v.setAgora(agora);
        v.setMensagem(msg);
        return v;
    }

    // ======================================================================================= problema da unidade

    private List<AnaliseChamadoVOs.Problema> problemas(ChamadoVOs.Resp c, Long solicitanteId) {
        List<SurtoVOs.ProblemaDaUnidade> l = surtoService.problemasDaUnidade(solicitanteId);
        if (l.isEmpty()) {
            return List.of();
        }
        Set<Long> ligados = itilVinculoMapper.selectList(new LambdaQueryWrapperX<ItilVinculoDO>()
                        .eq(ItilVinculoDO::getObjeto, ItilVOs.PROBLEMA).eq(ItilVinculoDO::getAlvo, ItilVOs.CHAMADO)
                        .eq(ItilVinculoDO::getAlvoId, c.getId())).stream()
                .map(ItilVinculoDO::getObjetoId).collect(Collectors.toSet());
        return l.stream().limit(3).map(p -> {
            AnaliseChamadoVOs.Problema v = new AnaliseChamadoVOs.Problema();
            v.setId(p.getId());
            v.setTitulo(p.getTitulo());
            v.setChamados(p.getPessoas());
            v.setLigado(ligados.contains(p.getId()));
            return v;
        }).toList();
    }

}
