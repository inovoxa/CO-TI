package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.config.InventarioProperties;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.ComponenteDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbComponenteMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.IMPRESSORAS_PLANILHA_INVALIDA;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.RELATORIO_GRANDE_DEMAIS;

/**
 * Impressoras do inventário: a lista com o que é de impressora (contador de páginas, páginas no mês, nível do toner e
 * dos outros suprimentos, porta de switch) e a planilha. Nome, modelo, série e IP vêm do SNMP; pela planilha mudam
 * patrimônio, unidade, situação e observação.
 */
@Service
public class ImpressoraInventarioService {

    static final int LIMITE_LINHAS = 10_000;
    private static final int LOTE = 500;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    static final List<String> COLUNAS = List.of("ID", "Nome", "Fabricante", "Modelo", "Número de série", "IP", "MAC", "Unidade",
            "Patrimônio", "Situação", "Observação", "Contador de páginas", "Páginas no mês", "Suprimentos", "Último contato",
            "Switch / porta", "Firmware");

    /** Título (sem acento, minúsculo, só letras e números) → campo. Só estes entram; o resto só sai. */
    static final Map<String, String> TITULOS = Map.ofEntries(
            Map.entry("id", "id"), Map.entry("nome", "nome"),
            Map.entry("numerodeserie", "serie"), Map.entry("serie", "serie"), Map.entry("ns", "serie"), Map.entry("serialnumber", "serie"),
            Map.entry("unidade", "unidade"), Map.entry("patrimonio", "patrimonio"), Map.entry("situacao", "situacao"),
            Map.entry("observacao", "observacao"));

    @Resource
    private AtivoService ativoService;
    @Resource
    private TelefoneInventarioService telefoneInventarioService;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbComponenteMapper cmdbComponenteMapper;
    @Resource
    private InventarioProperties inventarioProperties;
    @Resource
    private AuditoriaService auditoria;
    @Resource
    private JdbcTemplate jdbcTemplate;

    // ======================================================================================= lista

    public PageResult<AtivoVOs.Resp> pagina(AtivoVOs.PaginaReq req) {
        req.setTipo("impressora");
        PageResult<AtivoVOs.Resp> p = ativoService.pagina(req);
        completar(p.getList());
        return p;
    }

    /** Totais dos atalhos da tela */
    public Map<String, Object> contagens() {
        int limite = ativoService.limiteSuprimento();
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("todas", cmdbAtivoMapper.selectCount(AtivoDO::getTipo, "impressora"));
        c.put("suprimento_baixo", cmdbAtivoMapper.selectCount(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getTipo, "impressora")
                .ne(AtivoDO::getSituacao, "baixado").apply(AtivoService.MENOR_SUPRIMENTO + " < {0}", limite)));
        c.put("sem_contato", cmdbAtivoMapper.selectCount(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getTipo, "impressora")
                .ne(AtivoDO::getSituacao, "baixado").ne(AtivoDO::getOrigem, "manual").lt(AtivoDO::getUltimoContato, ativoService.limiteContato())));
        c.put("limite", limite);
        c.put("dias", inventarioProperties.getSemContatoDias());
        return c;
    }

    /** Suprimentos (com o nível), páginas no mês e a porta de switch. */
    void completar(List<AtivoVOs.Resp> lista) {
        if (lista.isEmpty()) {
            return;
        }
        Map<Long, AtivoVOs.Resp> porId = lista.stream().collect(Collectors.toMap(AtivoVOs.Resp::getId, r -> r, (a, b) -> a));
        Long[] ids = porId.keySet().toArray(Long[]::new);
        for (ComponenteDO c : cmdbComponenteMapper.selectList(new LambdaQueryWrapperX<ComponenteDO>().eq(ComponenteDO::getTipo, "suprimento")
                .in(ComponenteDO::getAtivoId, porId.keySet()).orderByAsc(ComponenteDO::getId))) {
            AtivoVOs.Resp r = porId.get(c.getAtivoId());
            if (r == null) {
                continue;
            }
            Integer pct = percentual(c.getDados());
            String descricao = c.getDescricao() == null ? null : c.getDescricao().replaceFirst("\\s*·\\s*\\d{1,3}%$", "");
            if (r.getSuprimentos() == null) {
                r.setSuprimentos(new ArrayList<>());
            }
            r.getSuprimentos().add(new AtivoVOs.Suprimento(descricao, pct));
            if (pct != null && (r.getMenorSuprimento() == null || pct < r.getMenorSuprimento())) {
                r.setMenorSuprimento(pct);
            }
        }
        // o que já imprimiu neste mês: contador de agora menos a última leitura de antes do dia 1 (zerou o contador: nada)
        jdbcTemplate.query("SELECT a.id, a.paginas - (SELECT l.paginas FROM cmdb.leitura_paginas l WHERE l.ativo_id = a.id"
                        + " AND l.dia < date_trunc('month', current_date) ORDER BY l.dia DESC LIMIT 1) AS mes"
                        + " FROM cmdb.ativo a WHERE a.id = ANY (?) AND a.paginas IS NOT NULL",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", ids)),
                (RowCallbackHandler) rs -> {
                    AtivoVOs.Resp r = porId.get(rs.getLong("id"));
                    long mes = rs.getLong("mes");
                    if (r != null && !rs.wasNull() && mes >= 0) {
                        r.setPaginasMes(mes);
                    }
                });
        telefoneInventarioService.switchPorta(porId, ids);
    }

    static Integer percentual(String dados) {
        try {
            Map<String, String> d = JsonUtils.parseObject(dados, new TypeReference<Map<String, String>>() {
            });
            String v = d == null ? null : d.get("percentual");
            return v == null || !v.matches("\\d{1,3}") ? null : Integer.parseInt(v);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ======================================================================================= planilha

    public List<Planilha.Aba> exportar(AtivoVOs.PaginaReq filtro, Long userId) {
        filtro.setTipo("impressora");
        filtro.setPageSize(LOTE);
        List<List<Object>> linhas = new ArrayList<>();
        int pagina = 1;
        while (true) {
            filtro.setPageNo(pagina++);
            PageResult<AtivoVOs.Resp> p = ativoService.pagina(filtro);
            if (p.getTotal() > LIMITE_LINHAS) {
                throw exception(RELATORIO_GRANDE_DEMAIS, p.getTotal(), LIMITE_LINHAS);
            }
            completar(p.getList());
            p.getList().forEach(a -> linhas.add(linha(a)));
            if (p.getList().isEmpty() || linhas.size() >= p.getTotal()) {
                break;
            }
        }
        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("relatorio", "inventario_impressoras");
        detalhes.put("linhas", linhas.size());
        auditoria.registrar("relatorio.exportado", userId, null, detalhes);
        return List.of(new Planilha.Aba("Impressoras", COLUNAS, linhas));
    }

    static List<Object> linha(AtivoVOs.Resp a) {
        String suprimentos = a.getSuprimentos() == null ? null : a.getSuprimentos().stream()
                .map(s -> s.getDescricao() + (s.getPercentual() == null ? "" : " " + s.getPercentual() + "%")).collect(Collectors.joining("; "));
        return Arrays.asList(a.getId(), a.getNome(), a.getFabricante(), a.getModelo(), a.getNumeroSerie(), a.getIp(), a.getMac(),
                a.getDeptNome(), a.getPatrimonio(), TelefoneInventarioService.SITUACOES.getOrDefault(a.getSituacao(), a.getSituacao()),
                a.getObservacao(), a.getPaginas(), a.getPaginasMes(), suprimentos,
                a.getUltimoContato() == null ? null : DATA_HORA.format(a.getUltimoContato()),
                a.getSwitchNome() == null ? null : a.getSwitchNome() + " · " + a.getSwitchPorta(), a.getFirmware());
    }

    private record Plano(List<AtivoVOs.AtualizarReq> atualizar, ImportacaoVOs.Previa previa) {
    }

    public ImportacaoVOs.Previa analisar(InputStream arquivo) {
        return planejar(arquivo).previa();
    }

    /** Refaz a análise e aplica. As que não estão no arquivo só ficam como Baixado se estiverem em {@code baixarIds}. */
    @Transactional(rollbackFor = Exception.class)
    public ImportacaoVOs.Resultado importar(InputStream arquivo, Collection<Long> baixarIds, Long userId) {
        Plano p = planejar(arquivo);
        p.atualizar().forEach(r -> ativoService.atualizar(r, userId));
        Set<Long> baixar = baixarIds == null ? Set.of() : p.previa().getAusentes().stream().map(ImportacaoVOs.Item::getId)
                .filter(baixarIds::contains).collect(Collectors.toSet());
        for (Long id : baixar) {
            AtivoVOs.AtualizarReq s = new AtivoVOs.AtualizarReq();
            s.setId(id);
            s.setSituacao("baixado");
            ativoService.atualizar(s, userId);
        }
        ImportacaoVOs.Resultado r = new ImportacaoVOs.Resultado();
        r.setAtualizados(p.previa().getAlterados().size());
        r.setRemovidos(baixar.size());
        r.setSemMudanca(p.previa().getSemMudanca());
        r.setRecusados(p.previa().getRecusados());
        auditoria.registrar("inventario.importar_impressoras", userId, null, Map.of("atualizados", r.getAtualizados(),
                "baixados", r.getRemovidos(), "recusados", r.getRecusados()));
        return r;
    }

    private Plano planejar(InputStream arquivo) {
        List<Planilha.Linha> linhas;
        try {
            linhas = Planilha.ler(arquivo, TITULOS, "id", LIMITE_LINHAS + 1);
        } catch (IOException e) {
            throw exception(IMPRESSORAS_PLANILHA_INVALIDA, "envie um arquivo .xlsx com a coluna ID (a planilha exportada desta tela serve)");
        }
        if (linhas.isEmpty() || linhas.size() > LIMITE_LINHAS) {
            throw exception(IMPRESSORAS_PLANILHA_INVALIDA, linhas.isEmpty() ? "o arquivo não tem nenhuma linha preenchida"
                    : "o limite é de " + LIMITE_LINHAS + " linhas");
        }
        // as impressoras que quem importa enxerga (escopo de unidade)
        List<AtivoDO> impressoras = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getTipo, "impressora"));
        Map<Long, AtivoDO> porId = impressoras.stream().collect(Collectors.toMap(AtivoDO::getId, a -> a));
        Map<String, AtivoDO> porSerie = new HashMap<>();
        impressoras.stream().filter(a -> a.getNumeroSerie() != null && !a.getNumeroSerie().isBlank())
                .forEach(a -> porSerie.putIfAbsent(a.getNumeroSerie().strip().toUpperCase(Locale.ROOT), a));
        Map<Long, String> nomes = ativoService.unidadesPorDept();
        Map<String, List<Long>> deptPorNome = new HashMap<>();
        nomes.forEach((id, nome) -> deptPorNome.computeIfAbsent(chave(nome), k -> new ArrayList<>()).add(id));

        Plano plano = new Plano(new ArrayList<>(), new ImportacaoVOs.Previa());
        Set<Long> vistos = new HashSet<>();
        for (Planilha.Linha l : linhas) {
            Map<String, String> c = l.campos();
            try {
                Long id = numero(c.get("id"));
                String serie = vazio(c.get("serie"));
                AtivoDO a = id != null ? porId.get(id) : serie == null ? null : porSerie.get(serie.toUpperCase(Locale.ROOT));
                if (a == null) {
                    throw new IllegalArgumentException(id != null
                            ? "o ID " + id + " não é uma impressora cadastrada (ou é de uma unidade fora do seu acesso)"
                            : "informe o ID (impressora nova entra sozinha pelo SNMP, não pela planilha)");
                }
                if (!vistos.add(a.getId())) {
                    throw new IllegalArgumentException("a impressora \"" + a.getNome() + "\" aparece mais de uma vez no arquivo");
                }
                alterar(plano, c, a, nomes, deptPorNome);
            } catch (IllegalArgumentException | ServiceException e) {
                plano.previa().setRecusados(plano.previa().getRecusados() + 1);
                if (plano.previa().getErros().size() < 100) {
                    plano.previa().getErros().add("Linha " + l.numero() + ": " + e.getMessage());
                }
            }
        }
        for (AtivoDO a : impressoras) {
            if (!vistos.contains(a.getId()) && !"baixado".equals(a.getSituacao())) {
                plano.previa().getAusentes().add(item(a.getId(), rotulo(a), List.of(), "Fica como Baixada; o histórico continua na ficha."));
            }
        }
        return plano;
    }

    private void alterar(Plano plano, Map<String, String> c, AtivoDO a, Map<Long, String> nomes, Map<String, List<Long>> deptPorNome) {
        AtivoVOs.AtualizarReq r = new AtivoVOs.AtualizarReq();
        r.setId(a.getId());
        List<ImportacaoVOs.Mudanca> m = new ArrayList<>();
        // célula em branco apaga patrimônio e observação; coluna que não está no arquivo não mexe em nada
        String patrimonio = InventarioAgenteService.limpar(c.get("patrimonio"), 100);
        if (c.containsKey("patrimonio") && comparar(m, "Patrimônio", vazio(a.getPatrimonio()), patrimonio)) {
            r.setPatrimonio(Objects.toString(patrimonio, ""));
        }
        String observacao = InventarioAgenteService.limpar(c.get("observacao"), 2000);
        if (c.containsKey("observacao") && comparar(m, "Observação", vazio(a.getObservacao()), observacao)) {
            r.setObservacao(Objects.toString(observacao, ""));
        }
        String situacao = TelefoneInventarioService.situacao(c.get("situacao"));
        if (situacao != null && comparar(m, "Situação", TelefoneInventarioService.SITUACOES.get(a.getSituacao()),
                TelefoneInventarioService.SITUACOES.get(situacao))) {
            r.setSituacao(situacao);
        }
        String unidade = vazio(c.get("unidade"));
        if (unidade != null) {
            List<Long> l = deptPorNome.getOrDefault(chave(unidade), List.of());
            if (l.size() != 1) {
                throw new IllegalArgumentException(l.isEmpty() ? "a unidade \"" + unidade + "\" não existe (confira o nome em Unidades e endereços)"
                        : "há mais de uma unidade chamada \"" + unidade + "\"");
            }
            if (comparar(m, "Unidade", a.getDeptId() == null ? null : nomes.get(a.getDeptId()), nomes.get(l.get(0)))) {
                r.setDeptId(l.get(0));
            }
        }
        if (m.isEmpty()) {
            plano.previa().setSemMudanca(plano.previa().getSemMudanca() + 1);
            return;
        }
        plano.previa().getAlterados().add(item(a.getId(), rotulo(a), m, null));
        plano.atualizar().add(r);
    }

    // ======================================================================================= apoio

    static String rotulo(AtivoDO a) {
        StringBuilder b = new StringBuilder(Objects.toString(a.getNome(), ""));
        if (a.getModelo() != null && !a.getModelo().isBlank()) {
            b.append(" · ").append(a.getModelo());
        }
        if (a.getIp() != null && !a.getIp().isBlank()) {
            b.append(" · ").append(a.getIp());
        }
        return b.toString();
    }

    private static Long numero(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return (long) Double.parseDouble(v.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("ID \"" + v + "\" não é um número");
        }
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String chave(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean comparar(List<ImportacaoVOs.Mudanca> l, String campo, String de, String para) {
        if (Objects.equals(de, para)) {
            return false;
        }
        l.add(new ImportacaoVOs.Mudanca(campo, de, para));
        return true;
    }

    private static ImportacaoVOs.Item item(Long id, String nome, List<ImportacaoVOs.Mudanca> mudancas, String aviso) {
        ImportacaoVOs.Item i = new ImportacaoVOs.Item();
        i.setId(id);
        i.setNome(nome);
        i.setMudancas(mudancas);
        i.setAviso(aviso);
        return i;
    }

}
