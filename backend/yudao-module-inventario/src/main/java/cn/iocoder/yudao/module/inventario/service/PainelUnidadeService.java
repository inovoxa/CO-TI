package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AlertaAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.ChamadoAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAlertaAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbChamadoAtivoMapper;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoMapper;
import cn.iocoder.yudao.module.itsm.enums.ChamadoStatus;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Painel de uma unidade: o que o inventário sabe dela numa página só (equipamentos, discos, problemas, alertas,
 * chamados, faixas de IP e o plano de renovação). Os ativos são os do filtro de unidade da tela Ativos (com os
 * subsetores), então os números batem com o que se vê ao clicar; tudo passa pelo escopo de unidade de quem consulta.
 */
@Service
public class PainelUnidadeService {

    @Resource
    private AtivoService ativoService;
    @Resource
    private RenovacaoInventarioService renovacaoInventarioService;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private CmdbAlertaAtivoMapper cmdbAlertaAtivoMapper;
    @Resource
    private CmdbChamadoAtivoMapper cmdbChamadoAtivoMapper;
    @Resource
    private ChamadoMapper chamadoMapper;
    @Resource
    private DeptApi deptApi;
    @Resource
    private JdbcTemplate jdbcTemplate;

    @Data
    public static class Painel {
        private Long deptId;
        private String unidade;
        /** Ativos não baixados por tipo (desktop, notebook, impressora...) */
        private Map<String, Long> porTipo = new LinkedHashMap<>();
        /** Computadores (desktop e notebook) em uso */
        private long computadores;
        /** Dos computadores em uso: ssd | misto | hdd | desconhecido | (sem informação) */
        private Map<String, Long> discos = new LinkedHashMap<>();
        private long semSuporte;
        private long antivirus;
        private long semContato;
        private long semPatrimonio;
        private long estoque;
        private long manutencao;
        private long telefones;
        private long telefonesSemRamal;
        private List<String> faixas = new ArrayList<>();
        private List<Map<String, Object>> alertas = new ArrayList<>();
        private long alertasAbertos;
        private List<Map<String, Object>> chamados = new ArrayList<>();
        private long renovacaoSubstituir;
        private long renovacaoMelhorar;
        private long movimentacoes30Dias;
    }

    public Painel painel(Long deptId) {
        Painel p = new Painel();
        p.setDeptId(deptId);
        p.setUnidade(unidadeRedeService.unidadeDe(List.of(deptId)).getOrDefault(deptId, "#" + deptId));
        AtivoVOs.PaginaReq req = new AtivoVOs.PaginaReq();
        req.setDeptId(deptId);
        req.setSituacao("nao_baixado");
        List<AtivoDO> ativos = ativoService.filtrar(req);
        LocalDateTime limite = ativoService.limiteContato();
        Map<String, Long> porTipo = new TreeMap<>();
        Map<String, Long> discos = new LinkedHashMap<>();
        for (String d : List.of("ssd", "misto", "hdd", "desconhecido")) {
            discos.put(d, 0L);
        }
        for (AtivoDO a : ativos) {
            porTipo.merge(Objects.toString(a.getTipo(), "outro"), 1L, Long::sum);
            if ("estoque".equals(a.getSituacao())) {
                p.setEstoque(p.getEstoque() + 1);
            } else if ("manutencao".equals(a.getSituacao())) {
                p.setManutencao(p.getManutencao() + 1);
            }
            if ("telefone".equals(a.getTipo())) {
                p.setTelefones(p.getTelefones() + 1);
                if (a.getRamal() == null || a.getRamal().isBlank()) {
                    p.setTelefonesSemRamal(p.getTelefonesSemRamal() + 1);
                }
            }
            if (!Set.of("desktop", "notebook").contains(a.getTipo()) || !"em_uso".equals(a.getSituacao())) {
                continue;
            }
            p.setComputadores(p.getComputadores() + 1);
            discos.merge(a.getDiscoTipo() == null ? "(sem informação)" : a.getDiscoTipo(), 1L, Long::sum);
            if (Boolean.TRUE.equals(a.getSoSemSuporte())) {
                p.setSemSuporte(p.getSemSuporte() + 1);
            }
            boolean doAgente = !"manual".equals(a.getOrigem());
            if (doAgente && Set.of("desatualizado", "ausente").contains(a.getAntivirus())) {
                p.setAntivirus(p.getAntivirus() + 1);
            }
            if (doAgente && a.getUltimoContato() != null && a.getUltimoContato().isBefore(limite)) {
                p.setSemContato(p.getSemContato() + 1);
            }
            if (a.getPatrimonio() == null || a.getPatrimonio().isBlank()) {
                p.setSemPatrimonio(p.getSemPatrimonio() + 1);
            }
        }
        p.getPorTipo().putAll(porTipo);
        discos.entrySet().removeIf(e -> e.getValue() == 0);
        p.getDiscos().putAll(discos);

        // a unidade e os subsetores (os mesmos do filtro de ativos)
        Set<Long> depts = new HashSet<>(List.of(deptId));
        deptApi.getChildDeptList(deptId).forEach(d -> depts.add(d.getId()));
        jdbcTemplate.query("SELECT cidr FROM cmdb.unidade_rede WHERE dept_id = ANY (?) ORDER BY cidr",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", depts.toArray())),
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> p.getFaixas().add(rs.getString(1)));

        // alertas abertos (o mapper aplica o escopo de unidade)
        List<AlertaAtivoDO> alertas = cmdbAlertaAtivoMapper.selectList(new LambdaQueryWrapperX<AlertaAtivoDO>()
                .in(AlertaAtivoDO::getDeptId, depts).isNull(AlertaAtivoDO::getFim).orderByDesc(AlertaAtivoDO::getInicio));
        p.setAlertasAbertos(alertas.size());
        alertas.stream().limit(10).forEach(a -> p.getAlertas().add(Map.of("id", a.getId(), "titulo", a.getTitulo(), "inicio", a.getInicio())));

        // chamados abertos ligados aos ativos da unidade
        Set<Long> ids = ativos.stream().map(AtivoDO::getId).collect(Collectors.toSet());
        if (!ids.isEmpty()) {
            Set<Long> chamadoIds = cmdbChamadoAtivoMapper.selectList(new LambdaQueryWrapperX<ChamadoAtivoDO>().in(ChamadoAtivoDO::getAtivoId, ids))
                    .stream().map(ChamadoAtivoDO::getChamadoId).collect(Collectors.toSet());
            if (!chamadoIds.isEmpty()) {
                chamadoMapper.selectByIds(chamadoIds).stream().filter(c -> ChamadoStatus.de(c.getStatus()).aberto())
                        .sorted(Comparator.comparing(ChamadoDO::getAbertoEm, Comparator.nullsLast(Comparator.reverseOrder())))
                        .limit(10).forEach(c -> p.getChamados().add(Map.of("id", c.getId(), "titulo", c.getTitulo(),
                                "abertoEm", c.getAbertoEm() == null ? "" : c.getAbertoEm())));
            }
        }

        RenovacaoInventarioService.Resultado r = renovacaoInventarioService.planejar(deptId);
        p.setRenovacaoSubstituir(r.getSubstituir());
        p.setRenovacaoMelhorar(r.getMelhorar());
        if (!ids.isEmpty()) {
            jdbcTemplate.query("""
                            SELECT count(*) FROM cmdb.historico WHERE deleted = 0 AND campo = 'dept_id' AND quando >= ? AND ativo_id = ANY (?)
                            """, ps -> {
                        ps.setTimestamp(1, java.sql.Timestamp.valueOf(LocalDateTime.now().minusDays(30)));
                        ps.setArray(2, ps.getConnection().createArrayOf("bigint", ids.toArray()));
                    },
                    (org.springframework.jdbc.core.RowCallbackHandler) rs -> p.setMovimentacoes30Dias(rs.getLong(1)));
        }
        return p;
    }

}
