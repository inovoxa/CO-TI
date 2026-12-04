package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SegurancaVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dominio.NotaSeguranca;
import cn.iocoder.yudao.module.inventario.dominio.SoftwareDesatualizado;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Nota de segurança por computador e por unidade, juntando o que o CO-TI já sabe: antivírus, sistema sem suporte,
 * softwares suspeitos, sem suporte ou desatualizados (sem os aceitos por exceção) e computador sem comunicação. Também
 * monta o "Meu computador" do portal.
 */
@Service
public class SegurancaService {

    static final int MAQUINAS_MAXIMO = 500;
    static final int DIAS_SEM_COMUNICACAO = 30;

    @Resource
    private SoftwareDesatualizadoService softwareDesatualizadoService;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private JdbcTemplate jdbcTemplate;

    /** Riscos de software de cada computador (sem os aceitos), com os programas: computador → situação → nomes. */
    private Map<Long, Map<String, List<String>>> softwares() {
        Map<Long, Map<String, List<String>>> m = new HashMap<>();
        for (SoftwareDesatualizadoService.Instalacao i : softwareDesatualizadoService.avaliar().instalacoes()) {
            if (i.situacao() != null && i.aceite() == null) {
                m.computeIfAbsent(i.ativoId(), k -> new HashMap<>()).computeIfAbsent(i.situacao(), k -> new ArrayList<>())
                        .add(i.regra().getNome());
            }
        }
        return m;
    }

    private static NotaSeguranca.Fatos fatos(AtivoDO a, Map<String, List<String>> sw, LocalDateTime corte) {
        Map<String, List<String>> s = sw == null ? Map.of() : sw;
        return new NotaSeguranca.Fatos(a.getAntivirus(), !"manual".equals(a.getOrigem()), Boolean.TRUE.equals(a.getSoSemSuporte()),
                s.containsKey(SoftwareDesatualizado.SUSPEITO), s.containsKey(SoftwareDesatualizado.SEM_SUPORTE),
                s.containsKey(SoftwareDesatualizado.DESATUALIZADO), a.getUltimoContato() != null && a.getUltimoContato().isBefore(corte));
    }

    public SegurancaVOs.Resultado resultado(Long deptId) {
        return montar(deptId, MAQUINAS_MAXIMO);
    }

    public List<Planilha.Aba> planilha(Long deptId) {
        SegurancaVOs.Resultado r = montar(deptId, Integer.MAX_VALUE);
        List<List<Object>> maquinas = r.getMaquinas().stream().<List<Object>>map(m -> Arrays.asList(m.getNome(), m.getUnidade(),
                m.getUsuario(), m.getNota(), rotuloFaixa(m.getFaixa()), String.join("; ", m.getRiscos()), String.join("; ", m.getSoftwares()))).toList();
        List<List<Object>> unidades = r.getUnidades().stream().<List<Object>>map(u -> Arrays.asList(u.getUnidade(), u.getComputadores(),
                u.getMedia(), u.getCriticas(), u.getAtencao())).toList();
        return List.of(new Planilha.Aba("Computadores", List.of("Computador", "Unidade", "Usuário", "Nota", "Faixa", "Riscos", "Programas"), maquinas),
                new Planilha.Aba("Unidades", List.of("Unidade", "Computadores", "Nota média", "Críticos", "Em atenção"), unidades));
    }

    private SegurancaVOs.Resultado montar(Long deptId, int maximo) {
        // os mesmos computadores da tela de softwares: em uso, no escopo de quem consulta
        Map<Long, AtivoDO> ativos = softwareDesatualizadoService.ativosVisiveis(deptId);
        Map<Long, Map<String, List<String>>> sw = softwares();
        Map<Long, String> unidades = unidadeRedeService.unidadeDe(ativos.values().stream().map(AtivoDO::getDeptId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        LocalDateTime corte = LocalDateTime.now().minusDays(DIAS_SEM_COMUNICACAO);
        SegurancaVOs.Resultado r = new SegurancaVOs.Resultado();
        Map<String, SegurancaVOs.Unidade> porUnidade = new TreeMap<>();
        Map<String, int[]> somas = new HashMap<>();
        List<SegurancaVOs.Maquina> maquinas = new ArrayList<>();
        long soma = 0;
        for (AtivoDO a : ativos.values()) {
            List<NotaSeguranca.Risco> riscos = NotaSeguranca.riscos(fatos(a, sw.get(a.getId()), corte));
            int nota = NotaSeguranca.nota(riscos);
            String faixa = NotaSeguranca.faixa(nota);
            SegurancaVOs.Maquina m = new SegurancaVOs.Maquina();
            m.setAtivoId(a.getId());
            m.setNome(a.getNome());
            m.setDeptId(a.getDeptId());
            m.setUnidade(a.getDeptId() == null ? null : unidades.get(a.getDeptId()));
            m.setUsuario(a.getUsuarioLogin());
            m.setNota(nota);
            m.setFaixa(faixa);
            riscos.forEach(x -> m.getRiscos().add(x.rotulo));
            Optional.ofNullable(sw.get(a.getId())).ifPresent(s -> s.values().forEach(l -> l.stream().distinct().forEach(m.getSoftwares()::add)));
            maquinas.add(m);
            soma += nota;
            switch (faixa) {
                case "boa" -> r.setBoas(r.getBoas() + 1);
                case "atencao" -> r.setAtencao(r.getAtencao() + 1);
                default -> r.setCriticas(r.getCriticas() + 1);
            }
            riscos.forEach(x -> r.getRiscos().merge(x.rotulo, 1, Integer::sum));
            String nomeUnidade = m.getUnidade() == null ? "(sem unidade)" : m.getUnidade();
            SegurancaVOs.Unidade u = porUnidade.computeIfAbsent(nomeUnidade, k -> {
                SegurancaVOs.Unidade n = new SegurancaVOs.Unidade();
                n.setUnidade(k);
                return n;
            });
            u.setComputadores(u.getComputadores() + 1);
            somas.computeIfAbsent(nomeUnidade, k -> new int[1])[0] += nota;
            if ("critica".equals(faixa)) {
                u.setCriticas(u.getCriticas() + 1);
            } else if ("atencao".equals(faixa)) {
                u.setAtencao(u.getAtencao() + 1);
            }
            riscos.forEach(x -> u.getRiscos().merge(x.rotulo, 1, Integer::sum));
        }
        r.setComputadores(ativos.size());
        r.setMedia(ativos.isEmpty() ? 100 : (int) Math.round((double) soma / ativos.size()));
        porUnidade.values().forEach(u -> u.setMedia((int) Math.round((double) somas.get(u.getUnidade())[0] / u.getComputadores())));
        r.setUnidades(porUnidade.values().stream().sorted(Comparator.comparingInt(SegurancaVOs.Unidade::getMedia)
                .thenComparing(SegurancaVOs.Unidade::getCriticas, Comparator.reverseOrder())).toList());
        maquinas.sort(Comparator.comparingInt(SegurancaVOs.Maquina::getNota).thenComparing(SegurancaVOs.Maquina::getNome, String.CASE_INSENSITIVE_ORDER));
        r.setCortado(maquinas.size() > maximo);
        r.setMaquinas(maquinas.stream().limit(maximo).toList());
        return r;
    }

    static String rotuloFaixa(String f) {
        return switch (f) {
            case "boa" -> "Boa";
            case "atencao" -> "Atenção";
            default -> "Crítica";
        };
    }

    // ------------------------------------------------------------------ "Meu computador" (portal)

    /**
     * Os computadores (e outros equipamentos) em uso ligados à pessoa, com avisos em linguagem simples. Sem escopo de
     * unidade: o filtro é o próprio usuário.
     */
    @DataPermission(enable = false)
    public List<SegurancaVOs.MeuComputador> meus(Long userId) {
        List<AtivoDO> l = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getUsuarioId, userId)
                .eq(AtivoDO::getSituacao, "em_uso").isNull(AtivoDO::getMescladoEm).ne(AtivoDO::getTipo, "telefone")
                .orderByAsc(AtivoDO::getNome));
        if (l.isEmpty()) {
            return List.of();
        }
        Map<Long, Map<String, List<String>>> sw = softwares();
        Map<Long, String> unidades = unidadeRedeService.unidadeDe(l.stream().map(AtivoDO::getDeptId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        Map<Long, Integer> chamados = new HashMap<>();
        jdbcTemplate.query("""
                        SELECT ca.ativo_id, count(DISTINCT c.id) FROM cmdb.chamado_ativo ca
                        JOIN itsm.chamado c ON c.id = ca.chamado_id AND c.deleted = 0 AND c.status NOT IN (5, 6)
                        WHERE ca.deleted = 0 AND ca.ativo_id = ANY (?) GROUP BY ca.ativo_id
                        """,
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", l.stream().map(AtivoDO::getId).toArray())),
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> chamados.put(rs.getLong(1), rs.getInt(2)));
        List<SegurancaVOs.MeuComputador> r = new ArrayList<>();
        for (AtivoDO a : l) {
            SegurancaVOs.MeuComputador m = new SegurancaVOs.MeuComputador();
            m.setId(a.getId());
            m.setNome(a.getNome());
            m.setTipo(a.getTipo());
            m.setPatrimonio(a.getPatrimonio());
            m.setFabricante(a.getFabricante());
            m.setModelo(a.getModelo());
            m.setNumeroSerie(a.getNumeroSerie());
            m.setSistema(a.getSoNome() == null ? null : a.getSoNome() + (a.getSoVersao() == null ? "" : " " + a.getSoVersao()));
            m.setProcessador(a.getCpu());
            m.setMemoriaMb(a.getMemoriaMb());
            m.setDiscoTotalMb(a.getDiscoTotalMb());
            m.setDiscoLivreMb(a.getDiscoLivreMb());
            m.setDiscoTipo(a.getDiscoTipo());
            m.setIp(a.getIp());
            m.setUnidade(a.getDeptId() == null ? null : unidades.get(a.getDeptId()));
            m.setUltimoContato(a.getUltimoContato());
            m.setChamadosAbertos(chamados.getOrDefault(a.getId(), 0));
            m.setAvisos(avisos(a, sw.getOrDefault(a.getId(), Map.of())));
            r.add(m);
        }
        return r;
    }

    /** O que a pessoa precisa saber da própria máquina, sem termos técnicos. */
    static List<Map<String, String>> avisos(AtivoDO a, Map<String, List<String>> sw) {
        List<Map<String, String>> l = new ArrayList<>();
        boolean comAgente = !"manual".equals(a.getOrigem());
        if (sw.containsKey(SoftwareDesatualizado.SUSPEITO)) {
            l.add(Map.of("nivel", "perigo", "texto", "Há programa não autorizado instalado (" + String.join(", ", distintos(sw.get(SoftwareDesatualizado.SUSPEITO)))
                    + "). Não use; a equipe de TI vai remover."));
        }
        if (comAgente && Set.of("ausente", "desatualizado").contains(a.getAntivirus())) {
            l.add(Map.of("nivel", "perigo", "texto", "O antivírus está " + a.getAntivirus() + ". Avise a equipe de TI."));
        }
        if (Boolean.TRUE.equals(a.getSoSemSuporte())) {
            l.add(Map.of("nivel", "atencao", "texto", "O sistema desta máquina não recebe mais atualizações de segurança. "
                    + "A equipe de TI vai planejar a atualização ou a troca."));
        }
        if (sw.containsKey(SoftwareDesatualizado.SEM_SUPORTE)) {
            l.add(Map.of("nivel", "atencao", "texto", String.join(", ", distintos(sw.get(SoftwareDesatualizado.SEM_SUPORTE)))
                    + " não recebe mais atualizações de segurança. A equipe de TI vai planejar a troca."));
        }
        if (a.getDiscoTotalMb() != null && a.getDiscoTotalMb() > 0 && a.getDiscoLivreMb() != null
                && a.getDiscoLivreMb() * 100 / a.getDiscoTotalMb() < 10) {
            l.add(Map.of("nivel", "atencao", "texto", "O disco está quase cheio (" + a.getDiscoLivreMb() / 1024 + " GB livres). "
                    + "Apague arquivos que não usa ou peça ajuda à equipe de TI."));
        }
        if (sw.containsKey(SoftwareDesatualizado.DESATUALIZADO)) {
            l.add(Map.of("nivel", "info", "texto", "Há programas desatualizados (" + String.join(", ", distintos(sw.get(SoftwareDesatualizado.DESATUALIZADO)))
                    + "). Reinicie o computador ao fim do dia para as atualizações automáticas terminarem."));
        }
        return l;
    }

    private static List<String> distintos(List<String> l) {
        return l.stream().distinct().limit(5).toList();
    }

}
