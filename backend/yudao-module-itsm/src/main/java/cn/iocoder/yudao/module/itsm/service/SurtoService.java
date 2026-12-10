package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ChamadoVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ItilVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SurtoVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.CategoriaDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoAtorDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ItilVinculoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ProblemaDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.CategoriaMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoAtorMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ItilVinculoMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ProblemaMapper;
import cn.iocoder.yudao.module.itsm.dominio.Surto;
import cn.iocoder.yudao.module.itsm.enums.AtorTipo;
import cn.iocoder.yudao.module.itsm.enums.ChamadoStatus;
import cn.iocoder.yudao.module.itsm.enums.ProblemaStatus;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.monitor.UnidadeDoSetorService;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.itsm.enums.ErrorCodeConstants.*;

/**
 * Problema em massa na unidade. Para o técnico: chamados recentes da mesma unidade sobre o mesmo assunto, para juntar
 * num problema com um clique; a solução do problema já desce para todos os chamados ligados. Para quem vai abrir
 * chamado: os problemas abertos da unidade dele, para só dizer "é o meu caso" e ser avisado junto.
 *
 * <p>Nada é copiado: a unidade sai do setor do chamado na hora, e o agrupamento é o vínculo problema → chamado que
 * já existe.
 */
@Service
public class SurtoService {

    private static final String PROBLEMA = ItilVOs.PROBLEMA;
    private static final String CHAMADO = ItilVOs.CHAMADO;

    @Resource
    private ChamadoMapper chamadoMapper;
    @Resource
    private ChamadoAtorMapper chamadoAtorMapper;
    @Resource
    private ProblemaMapper problemaMapper;
    @Resource
    private ItilVinculoMapper itilVinculoMapper;
    @Resource
    private CategoriaMapper categoriaMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private UnidadeDoSetorService unidadeDoSetorService;
    @Resource
    private ChamadoEscopo escopo;
    @Resource
    private ProblemaService problemaService;
    @Resource
    private ChamadoService chamadoService;
    @Resource
    private ItilApoio apoio;

    @Value("${coti.itsm.surto.minutos:60}")
    private int minutos;
    @Value("${coti.itsm.surto.minimo:3}")
    private int minimo;

    // ------------------------------------------------------------------ técnico

    /**
     * Grupos que pedem atenção: chamados abertos nos últimos minutos, da mesma unidade e do mesmo assunto, com pelo
     * menos um ainda fora de problema. Se algum do grupo já está num problema aberto, ele é sugerido no lugar de
     * criar outro; nesse caso basta um chamado novo para avisar. Só entram chamados que o técnico enxerga.
     */
    @DataPermission(enable = false)
    public List<SurtoVOs.Grupo> grupos() {
        List<Integer> abertos = Arrays.stream(ChamadoStatus.values()).filter(ChamadoStatus::aberto)
                .map(ChamadoStatus::getCodigo).toList();
        List<ChamadoDO> recentes = chamadoMapper.selectList(new LambdaQueryWrapperX<ChamadoDO>()
                .in(ChamadoDO::getStatus, abertos).isNotNull(ChamadoDO::getDeptId)
                .ge(ChamadoDO::getAbertoEm, LocalDateTime.now().minusMinutes(minutos)));
        if (recentes.isEmpty()) {
            return List.of();
        }
        // chamados abertos que já estão em problema aberto entram também, mesmo antigos: o problema é a referência
        Map<Long, Long> problemaDoChamado = problemasAbertos();
        Set<Long> ids = recentes.stream().map(ChamadoDO::getId).collect(Collectors.toSet());
        Set<Long> faltam = problemaDoChamado.keySet().stream().filter(i -> !ids.contains(i)).collect(Collectors.toSet());
        List<ChamadoDO> todos = new ArrayList<>(recentes);
        if (!faltam.isEmpty()) {
            todos.addAll(chamadoMapper.selectList(new LambdaQueryWrapperX<ChamadoDO>().in(ChamadoDO::getId, faltam)
                    .in(ChamadoDO::getStatus, abertos).isNotNull(ChamadoDO::getDeptId)));
        }
        Map<Long, Long> unidade = unidadeDoSetorService.unidadeDe(todos.stream().map(ChamadoDO::getDeptId)
                .collect(Collectors.toSet()));
        Map<Long, ChamadoDO> porId = todos.stream().collect(Collectors.toMap(ChamadoDO::getId, Function.identity(), (a, b) -> a));
        List<Surto.Chamado> entrada = todos.stream().map(c -> new Surto.Chamado(c.getId(), unidade.get(c.getDeptId()),
                c.getCategoriaId(), c.getTitulo())).toList();
        Map<Long, String> nomesUnidade = unidadeDoSetorService.unidades();

        List<SurtoVOs.Grupo> r = new ArrayList<>();
        for (List<Surto.Chamado> g : Surto.agrupar(entrada, 2)) {
            List<Surto.Chamado> visiveis = g.stream().filter(c -> escopo.visivel(c.id())).toList();
            List<Surto.Chamado> soltos = visiveis.stream().filter(c -> !problemaDoChamado.containsKey(c.id())).toList();
            Long problemaId = visiveis.stream().map(c -> problemaDoChamado.get(c.id())).filter(Objects::nonNull)
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting())).entrySet().stream()
                    .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
            boolean avisar = !soltos.isEmpty() && (problemaId != null || visiveis.size() >= minimo);
            if (!avisar) {
                continue;
            }
            SurtoVOs.Grupo v = new SurtoVOs.Grupo();
            Long u = visiveis.get(0).unidade();
            v.setUnidadeId(u);
            v.setUnidade(nomesUnidade.get(u));
            v.setChamados(visiveis.stream().map(c -> item(porId.get(c.id()), problemaDoChamado.get(c.id())))
                    .sorted(Comparator.comparing(SurtoVOs.Item::getAbertoEm, Comparator.nullsFirst(Comparator.naturalOrder())))
                    .toList());
            v.setSoltos(soltos.size());
            if (problemaId != null) {
                ProblemaDO p = problemaMapper.selectById(problemaId);
                v.setProblemaId(problemaId);
                v.setProblema(p == null ? null : p.getTitulo());
            }
            r.add(v);
        }
        r.sort(Comparator.comparing((SurtoVOs.Grupo g) -> g.getChamados().size()).reversed());
        return r;
    }

    /**
     * Junta os chamados num problema: o informado ou um novo, criado a partir do primeiro chamado. Os que já estão
     * nele ficam como estão. Devolve o número do problema.
     */
    @Transactional(rollbackFor = Exception.class)
    public Long agrupar(SurtoVOs.AgruparReq req, Long userId) {
        List<Long> ids = req.getChamadoIds().stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw exception(CHAMADO_NAO_EXISTE);
        }
        Long problemaId = req.getProblemaId();
        List<Long> aVincular = ids;
        if (problemaId == null) {
            problemaId = problemaService.criarDoChamado(ids.get(0), userId);
            aVincular = ids.subList(1, ids.size());
        } else if (problemaMapper.selectById(problemaId) == null) {
            throw exception(PROBLEMA_NAO_EXISTE);
        }
        Set<Long> jaEstao = new HashSet<>(apoio.chamadosVinculados(PROBLEMA, problemaId));
        for (Long id : aVincular) {
            if (!jaEstao.contains(id)) {
                ItilVOs.VinculoReq v = new ItilVOs.VinculoReq();
                v.setObjetoId(problemaId);
                v.setAlvo(CHAMADO);
                v.setAlvoId(id);
                problemaService.vincular(v, userId);
            }
        }
        return problemaId;
    }

    // ------------------------------------------------------------------ quem vai abrir chamado

    /** Problemas abertos que já têm chamado da unidade da pessoa: "já sabemos disso". */
    @DataPermission(enable = false)
    public List<SurtoVOs.ProblemaDaUnidade> problemasDaUnidade(Long userId) {
        Long minha = unidadeDaPessoa(userId);
        if (minha == null) {
            return List.of();
        }
        Map<Long, Long> problemaDoChamado = problemasAbertos();
        if (problemaDoChamado.isEmpty()) {
            return List.of();
        }
        List<ChamadoDO> chamados = chamadoMapper.selectByIds(problemaDoChamado.keySet());
        Map<Long, Long> unidade = unidadeDoSetorService.unidadeDe(chamados.stream().map(ChamadoDO::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, List<ChamadoDO>> daUnidade = chamados.stream()
                .filter(c -> c.getDeptId() != null && minha.equals(unidade.get(c.getDeptId())))
                .collect(Collectors.groupingBy(c -> problemaDoChamado.get(c.getId())));
        if (daUnidade.isEmpty()) {
            return List.of();
        }
        Set<Long> meus = chamadoAtorMapper.selectList(new LambdaQueryWrapperX<ChamadoAtorDO>()
                        .eq(ChamadoAtorDO::getTipo, AtorTipo.SOLICITANTE.getCodigo()).eq(ChamadoAtorDO::getUserId, userId)
                        .in(ChamadoAtorDO::getChamadoId, problemaDoChamado.keySet())).stream()
                .map(ChamadoAtorDO::getChamadoId).collect(Collectors.toSet());
        Map<Long, ProblemaDO> problemas = problemaMapper.selectByIds(daUnidade.keySet()).stream()
                .collect(Collectors.toMap(ProblemaDO::getId, Function.identity()));
        return daUnidade.entrySet().stream().filter(e -> problemas.containsKey(e.getKey())).map(e -> {
            ProblemaDO p = problemas.get(e.getKey());
            SurtoVOs.ProblemaDaUnidade v = new SurtoVOs.ProblemaDaUnidade();
            v.setId(p.getId());
            v.setTitulo(p.getTitulo());
            v.setDesde(e.getValue().stream().map(ChamadoDO::getAbertoEm).filter(Objects::nonNull).min(Comparator.naturalOrder())
                    .orElse(p.getAbertoEm()));
            v.setPessoas(e.getValue().size());
            e.getValue().stream().map(ChamadoDO::getId).filter(meus::contains).findFirst().ifPresent(v::setMeuChamadoId);
            return v;
        }).sorted(Comparator.comparing(SurtoVOs.ProblemaDaUnidade::getDesde, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * "É o meu caso": abre um chamado em nome da pessoa já ligado ao problema, e ela recebe a solução junto com os
     * outros. Se ela já tem chamado aberto nesse problema, devolve o dele em vez de abrir outro.
     */
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public Long juntar(Long problemaId, Long userId) {
        SurtoVOs.ProblemaDaUnidade p = problemasDaUnidade(userId).stream().filter(x -> x.getId().equals(problemaId))
                .findFirst().orElseThrow(() -> exception(PROBLEMA_NAO_EXISTE));
        if (p.getMeuChamadoId() != null) {
            return p.getMeuChamadoId();
        }
        ProblemaDO problema = problemaMapper.selectById(problemaId);
        ChamadoVOs.AbrirReq req = new ChamadoVOs.AbrirReq();
        req.setTitulo(problema.getTitulo());
        req.setDescricao("<p>Estou com o mesmo problema que já está em atendimento na minha unidade.</p>");
        req.setTipo(1);
        req.setUrgencia(3);
        CategoriaDO cat = problema.getCategoriaId() == null ? null : categoriaMapper.selectById(problema.getCategoriaId());
        if (cat != null && Boolean.TRUE.equals(cat.getVisivelPortal()) && Boolean.TRUE.equals(cat.getAtivo())) {
            req.setCategoriaId(cat.getId());
        }
        Long chamadoId = chamadoService.abrirPortal(req, userId);
        // o vínculo vai direto: quem abre pelo portal não tem o escopo de técnico que o vincular confere
        itilVinculoMapper.insert(ItilVinculoDO.builder().objeto(PROBLEMA).objetoId(problemaId).alvo(CHAMADO)
                .alvoId(chamadoId).build());
        apoio.registrar(PROBLEMA, problemaId, userId, CHAMADO + "+", null, "#" + chamadoId);
        chamadoService.registrarSistema(chamadoId, userId, "problema+", null, "#" + problemaId + " " + problema.getTitulo());
        return chamadoId;
    }

    // ------------------------------------------------------------------ internos

    /** Chamado → problema aberto em que está (o mais recente, se estiver em mais de um). */
    private Map<Long, Long> problemasAbertos() {
        List<Integer> abertos = Arrays.stream(ProblemaStatus.values()).filter(ProblemaStatus::aberto)
                .map(ProblemaStatus::getCodigo).toList();
        Set<Long> problemas = problemaMapper.selectList(new LambdaQueryWrapperX<ProblemaDO>().in(ProblemaDO::getStatus, abertos))
                .stream().map(ProblemaDO::getId).collect(Collectors.toSet());
        if (problemas.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> r = new HashMap<>();
        itilVinculoMapper.selectList(new LambdaQueryWrapperX<ItilVinculoDO>().eq(ItilVinculoDO::getObjeto, PROBLEMA)
                        .in(ItilVinculoDO::getObjetoId, problemas).eq(ItilVinculoDO::getAlvo, CHAMADO)).forEach(v -> r.merge(v.getAlvoId(), v.getObjetoId(), Math::max));
        return r;
    }

    private Long unidadeDaPessoa(Long userId) {
        AdminUserDO u = adminUserMapper.selectById(userId);
        if (u == null || u.getDeptId() == null) {
            return null;
        }
        return unidadeDoSetorService.unidadeDe(List.of(u.getDeptId())).get(u.getDeptId());
    }

    private static SurtoVOs.Item item(ChamadoDO c, Long problemaId) {
        SurtoVOs.Item i = new SurtoVOs.Item();
        i.setId(c.getId());
        i.setTitulo(c.getTitulo());
        i.setAbertoEm(c.getAbertoEm());
        i.setStatus(c.getStatus());
        i.setProblemaId(problemaId);
        return i;
    }

}
