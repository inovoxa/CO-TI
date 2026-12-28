package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.config.InventarioProperties;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.RedeDispositivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbRedeDispositivoMapper;
import cn.iocoder.yudao.module.inventario.dominio.FabricanteMac;
import cn.iocoder.yudao.module.inventario.dominio.OidTelefone;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.RELATORIO_GRANDE_DEMAIS;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.TELEFONES_PLANILHA_INVALIDA;

/**
 * Telefones do inventário: a lista (com onde cada um foi visto na rede e em que porta de switch está) e a planilha, que
 * serve também para trazer os ramais da central de uma vez.
 */
@Service
public class TelefoneInventarioService {

    static final int LIMITE_LINHAS = 10_000;
    private static final int LOTE = 500;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    static final List<String> COLUNAS = List.of("ID", "Nome", "Número (ramal)", "MAC", "Fabricante", "Modelo", "Número de série",
            "IP", "Unidade", "Patrimônio", "Situação", "Observação", "Na lista de ramais", "Firmware", "Visto na rede",
            "Switch / porta");

    /**
     * Título (sem acento, minúsculo, só letras e números) → campo. Aceita também os nomes comuns na planilha exportada
     * da central telefônica. "Na lista de ramais", firmware, visto na rede e porta só saem: não são importados.
     */
    static final Map<String, String> TITULOS = Map.ofEntries(
            Map.entry("id", "id"), Map.entry("nome", "nome"),
            Map.entry("ramal", "ramal"), Map.entry("numeroramal", "ramal"), Map.entry("numero", "ramal"),
            Map.entry("telefone", "ramal"), Map.entry("phonenumber", "ramal"), Map.entry("extensao", "ramal"), Map.entry("extension", "ramal"), Map.entry("ext", "ramal"),
            Map.entry("mac", "mac"), Map.entry("enderecomac", "mac"), Map.entry("macaddress", "mac"), Map.entry("enderecofisico", "mac"),
            Map.entry("fabricante", "fabricante"), Map.entry("marca", "fabricante"), Map.entry("modelo", "modelo"), Map.entry("model", "modelo"),
            Map.entry("numerodeserie", "serie"), Map.entry("serie", "serie"), Map.entry("ns", "serie"), Map.entry("serialnumber", "serie"),
            Map.entry("ip", "ip"), Map.entry("enderecoip", "ip"), Map.entry("ipaddress", "ip"),
            Map.entry("unidade", "unidade"), Map.entry("patrimonio", "patrimonio"), Map.entry("situacao", "situacao"),
            Map.entry("observacao", "observacao"));

    static final Map<String, String> SITUACOES = Map.of("em_uso", "Em uso", "estoque", "Estoque", "manutencao", "Manutenção",
            "baixado", "Baixado");

    @Resource
    private AtivoService ativoService;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbRedeDispositivoMapper cmdbRedeDispositivoMapper;
    @Resource
    private InventarioProperties inventarioProperties;
    @Resource
    private AuditoriaService auditoria;
    @Resource
    private JdbcTemplate jdbcTemplate;

    // ======================================================================================= lista

    public PageResult<AtivoVOs.Resp> pagina(AtivoVOs.PaginaReq req) {
        req.setTipo("telefone");
        PageResult<AtivoVOs.Resp> p = ativoService.pagina(req);
        completar(p.getList());
        return p;
    }

    /** Totais dos atalhos da tela e os telefones que a descoberta de rede achou e ainda não viraram ativo. */
    public Map<String, Object> contagens() {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("todos", cmdbAtivoMapper.selectCount(AtivoDO::getTipo, "telefone"));
        c.put("sem_ramal", cmdbAtivoMapper.selectCount(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getTipo, "telefone")
                .ne(AtivoDO::getSituacao, "baixado").and(w -> w.isNull(AtivoDO::getRamal).or().eq(AtivoDO::getRamal, ""))));
        c.put("sem_sinal", cmdbAtivoMapper.selectCount(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getTipo, "telefone")
                .ne(AtivoDO::getSituacao, "baixado").apply(AtivoService.ULTIMO_SINAL + " < {0}", ativoService.limiteContato())));
        // prefixos da tabela interna, já validados (AA:BB:CC): seguro montar o IN
        List<String> prefixos = FabricanteMac.prefixosDoTipo("telefone");
        c.put("nao_cadastrados", prefixos.isEmpty() ? 0L : cmdbRedeDispositivoMapper.selectCount(new LambdaQueryWrapperX<RedeDispositivoDO>()
                .isNull(RedeDispositivoDO::getAtivoId).eq(RedeDispositivoDO::getIgnorado, false)
                .apply("left(mac, 8) IN (" + prefixos.stream().map(p -> "'" + p + "'").collect(Collectors.joining(",")) + ")")));
        c.put("dias", inventarioProperties.getSemContatoDias());
        return c;
    }

    /**
     * Última vez visto pela descoberta de rede, se está sem sinal, quem é o ramal na lista de ramais, a porta de switch
     * (a de menos MACs: a de acesso, não a de subida).
     */
    void completar(List<AtivoVOs.Resp> lista) {
        if (lista.isEmpty()) {
            return;
        }
        Map<Long, AtivoVOs.Resp> porId = lista.stream().collect(Collectors.toMap(AtivoVOs.Resp::getId, r -> r, (a, b) -> a));
        Long[] ids = porId.keySet().toArray(Long[]::new);
        Timestamp limite = Timestamp.valueOf(ativoService.limiteContato());
        jdbcTemplate.query("SELECT ativo.id, (SELECT max(r.ultima_vez) FROM cmdb.rede_dispositivo r WHERE r.ativo_id = ativo.id"
                        + " AND r.deleted = 0) AS visto, ativo.situacao <> 'baixado' AND " + AtivoService.ULTIMO_SINAL + " < ? AS sem_sinal"
                        + " FROM cmdb.ativo WHERE ativo.id = ANY (?)",
                ps -> {
                    ps.setTimestamp(1, limite);
                    ps.setArray(2, ps.getConnection().createArrayOf("bigint", ids));
                },
                (RowCallbackHandler) rs -> {
                    AtivoVOs.Resp r = porId.get(rs.getLong("id"));
                    if (r != null) {
                        r.setVistoNaRede(rs.getTimestamp("visto") == null ? null : rs.getTimestamp("visto").toLocalDateTime());
                        r.setSemSinal(rs.getBoolean("sem_sinal"));
                    }
                });
        // a lista de ramais do Service Desk: o contato da mesma unidade primeiro (só nome e setor, nada de celular)
        jdbcTemplate.query("SELECT DISTINCT ON (a.id) a.id, t.nome, t.setor FROM cmdb.ativo a"
                        + " JOIN itsm.telefone t ON t.deleted = 0 AND (trim(t.ramal) = trim(a.ramal)"
                        + " OR (length(regexp_replace(t.ramal, '[^0-9]', '', 'g')) >= 3"
                        + " AND length(regexp_replace(a.ramal, '[^0-9]', '', 'g')) >= " + OidTelefone.DIGITOS_NUMERO_COMPLETO
                        + " AND regexp_replace(a.ramal, '[^0-9]', '', 'g') LIKE '%' || regexp_replace(t.ramal, '[^0-9]', '', 'g'))"
                        + " OR (length(regexp_replace(t.telefone, '[^0-9]', '', 'g')) >= " + OidTelefone.DIGITOS_NUMERO_COMPLETO
                        + " AND right(regexp_replace(a.ramal, '[^0-9]', '', 'g'), 10) = right(regexp_replace(t.telefone, '[^0-9]', '', 'g'), 10)))"
                        + " LEFT JOIN monitor_unit u ON u.id = t.unidade_id AND u.deleted = 0"
                        + " WHERE a.id = ANY (?) AND coalesce(trim(a.ramal), '') <> ''"
                        + " ORDER BY a.id, (u.dept_id IS NOT DISTINCT FROM a.dept_id) DESC, t.id",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", ids)),
                (RowCallbackHandler) rs -> {
                    AtivoVOs.Resp r = porId.get(rs.getLong("id"));
                    if (r != null) {
                        String setor = rs.getString("setor");
                        r.setRamalNome(rs.getString("nome") + (setor == null || setor.isBlank() ? "" : " · " + setor));
                    }
                });
        switchPorta(porId, ids);
    }

    /** Switch e porta de cada ativo pelo MAC (a porta de menos MACs: a de acesso, não a de subida) */
    void switchPorta(Map<Long, AtivoVOs.Resp> porId, Long[] ids) {
        jdbcTemplate.query("SELECT DISTINCT ON (a.id) a.id, s.nome, p.porta FROM cmdb.ativo a"
                        + " JOIN cmdb.switch_porta p ON p.tipo = 'mac' AND p.mac = upper(a.mac) AND p.switch_id <> a.id"
                        + " AND p.macs_na_porta <= " + SwitchPortaService.MAXIMO_MACS_PORTA_DE_ACESSO
                        + " JOIN cmdb.ativo s ON s.id = p.switch_id AND s.deleted = 0"
                        + " WHERE a.id = ANY (?) AND a.mac IS NOT NULL ORDER BY a.id, p.macs_na_porta, p.visto_em DESC",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", ids)),
                (RowCallbackHandler) rs -> {
                    AtivoVOs.Resp r = porId.get(rs.getLong("id"));
                    if (r != null) {
                        r.setSwitchNome(rs.getString("nome"));
                        r.setSwitchPorta(rs.getString("porta"));
                    }
                });
    }

    // ======================================================================================= planilha

    public List<Planilha.Aba> exportar(AtivoVOs.PaginaReq filtro, Long userId) {
        filtro.setTipo("telefone");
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
        detalhes.put("relatorio", "inventario_telefones");
        detalhes.put("linhas", linhas.size());
        auditoria.registrar("relatorio.exportado", userId, null, detalhes);
        return List.of(new Planilha.Aba("Telefones", COLUNAS, linhas));
    }

    static List<Object> linha(AtivoVOs.Resp a) {
        return Arrays.asList(a.getId(), a.getNome(), a.getRamal(), a.getMac(), a.getFabricante(), a.getModelo(), a.getNumeroSerie(),
                a.getIp(), a.getDeptNome(), a.getPatrimonio(), SITUACOES.getOrDefault(a.getSituacao(), a.getSituacao()),
                a.getObservacao(), a.getRamalNome(), a.getFirmware(), a.getVistoNaRede() == null ? null : DATA_HORA.format(a.getVistoNaRede()),
                a.getSwitchNome() == null ? null : a.getSwitchNome() + " · " + a.getSwitchPorta());
    }

    /** O que uma linha da planilha faz: cria um telefone ou atualiza um que existe. */
    private record Operacao(AtivoVOs.CriarReq criar, String situacao, AtivoVOs.AtualizarReq atualizar) {
    }

    private record Plano(List<Operacao> operacoes, ImportacaoVOs.Previa previa) {
    }

    public ImportacaoVOs.Previa analisar(InputStream arquivo) {
        return planejar(arquivo).previa();
    }

    /**
     * Refaz a análise e aplica. Os telefones que não estão no arquivo só saem (ficam como Baixado, com o histórico) se
     * estiverem em {@code baixarIds}.
     */
    @Transactional(rollbackFor = Exception.class)
    public ImportacaoVOs.Resultado importar(InputStream arquivo, Collection<Long> baixarIds, Long userId) {
        Plano p = planejar(arquivo);
        for (Operacao o : p.operacoes()) {
            if (o.criar() != null) {
                Long id = ativoService.criar(o.criar(), userId, "Cadastrado pela planilha de telefones");
                if (o.criar().getMac() != null) {
                    // o que a descoberta de rede já tinha visto com este MAC passa a ser este telefone (e dá o IP, se faltar)
                    String mac = AtivoService.mac(o.criar().getMac());
                    jdbcTemplate.update("UPDATE cmdb.rede_dispositivo SET ativo_id = ?, update_time = now() WHERE upper(mac) = ?"
                            + " AND ativo_id IS NULL AND deleted = 0", id, mac);
                    jdbcTemplate.update("UPDATE cmdb.ativo a SET ip = d.ip, update_time = now() FROM cmdb.rede_dispositivo d"
                            + " WHERE a.id = ? AND a.ip IS NULL AND d.ativo_id = a.id AND d.deleted = 0 AND upper(d.mac) = ?", id, mac);
                }
                if (o.situacao() != null && !"em_uso".equals(o.situacao())) {
                    AtivoVOs.AtualizarReq s = new AtivoVOs.AtualizarReq();
                    s.setId(id);
                    s.setSituacao(o.situacao());
                    ativoService.atualizar(s, userId);
                }
            } else {
                ativoService.atualizar(o.atualizar(), userId);
            }
        }
        Set<Long> baixar = baixarIds == null ? Set.of() : p.previa().getAusentes().stream().map(ImportacaoVOs.Item::getId)
                .filter(baixarIds::contains).collect(Collectors.toSet());
        for (Long id : baixar) {
            AtivoVOs.AtualizarReq s = new AtivoVOs.AtualizarReq();
            s.setId(id);
            s.setSituacao("baixado");
            ativoService.atualizar(s, userId);
        }
        ImportacaoVOs.Resultado r = new ImportacaoVOs.Resultado();
        r.setAdicionados(p.previa().getNovos().size());
        r.setAtualizados(p.previa().getAlterados().size());
        r.setRemovidos(baixar.size());
        r.setSemMudanca(p.previa().getSemMudanca());
        r.setRecusados(p.previa().getRecusados());
        auditoria.registrar("inventario.importar_telefones", userId, null, Map.of("adicionados", r.getAdicionados(),
                "atualizados", r.getAtualizados(), "baixados", r.getRemovidos(), "recusados", r.getRecusados()));
        return r;
    }

    private Plano planejar(InputStream arquivo) {
        List<Planilha.Linha> linhas;
        try {
            linhas = Planilha.ler(arquivo, TITULOS, "mac", LIMITE_LINHAS + 1);
        } catch (IOException e) {
            throw exception(TELEFONES_PLANILHA_INVALIDA, "envie um arquivo .xlsx com a coluna MAC (a planilha exportada desta tela serve)");
        }
        if (linhas.isEmpty() || linhas.size() > LIMITE_LINHAS) {
            throw exception(TELEFONES_PLANILHA_INVALIDA, linhas.isEmpty() ? "o arquivo não tem nenhuma linha preenchida"
                    : "o limite é de " + LIMITE_LINHAS + " linhas");
        }
        // os telefones que quem importa enxerga (escopo de unidade)
        List<AtivoDO> telefones = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getTipo, "telefone"));
        Map<Long, AtivoDO> porId = telefones.stream().collect(Collectors.toMap(AtivoDO::getId, a -> a));
        Map<String, AtivoDO> porMac = new HashMap<>();
        telefones.stream().filter(a -> a.getMac() != null && !a.getMac().isBlank())
                .forEach(a -> porMac.putIfAbsent(a.getMac().toUpperCase(Locale.ROOT), a));
        // a coluna Unidade (na tela e no arquivo exportado) traz o nome em Unidades e endereços
        Map<Long, String> nomes = ativoService.unidadesPorDept();
        Map<String, List<Long>> deptPorNome = new HashMap<>();
        nomes.forEach((id, nome) -> deptPorNome.computeIfAbsent(chave(nome), k -> new ArrayList<>()).add(id));

        Plano plano = new Plano(new ArrayList<>(), new ImportacaoVOs.Previa());
        Set<Long> vistos = new HashSet<>();
        Set<String> macsNoArquivo = new HashSet<>();
        for (Planilha.Linha l : linhas) {
            Map<String, String> c = l.campos();
            try {
                Long id = numero(c.get("id"));
                String mac = AtivoService.mac(c.get("mac"));
                AtivoDO atual = null;
                if (id != null) {
                    atual = porId.get(id);
                    if (atual == null) {
                        throw new IllegalArgumentException("o ID " + id + " não é um telefone cadastrado (ou é de uma unidade fora do seu acesso)");
                    }
                } else if (mac != null) {
                    atual = porMac.get(mac);
                } else {
                    throw new IllegalArgumentException("informe o MAC (ou o ID, para telefone já cadastrado)");
                }
                // linha recusada também conta como presente: erro de digitação não vira baixa
                if (atual != null && !vistos.add(atual.getId())) {
                    throw new IllegalArgumentException("o telefone \"" + atual.getNome() + "\" aparece mais de uma vez no arquivo");
                }
                if (mac != null && !macsNoArquivo.add(mac)) {
                    throw new IllegalArgumentException("o MAC " + mac + " aparece mais de uma vez no arquivo");
                }
                String situacao = situacao(c.get("situacao"));
                Long dept = unidade(c.get("unidade"), deptPorNome);
                if (atual == null) {
                    novo(plano, c, mac, situacao, dept, nomes);
                } else {
                    alterar(plano, c, atual, mac, situacao, dept, nomes);
                }
            } catch (IllegalArgumentException | ServiceException e) {
                plano.previa().setRecusados(plano.previa().getRecusados() + 1);
                if (plano.previa().getErros().size() < 100) {
                    plano.previa().getErros().add("Linha " + l.numero() + ": " + e.getMessage());
                }
            }
        }
        for (AtivoDO a : telefones) {
            if (!vistos.contains(a.getId()) && !"baixado".equals(a.getSituacao())) {
                plano.previa().getAusentes().add(item(a.getId(), rotulo(a.getNome(), a.getRamal(), a.getMac()), List.of(),
                        "Fica como Baixado; o histórico continua na ficha."));
            }
        }
        return plano;
    }

    private void novo(Plano plano, Map<String, String> c, String mac, String situacao, Long dept, Map<Long, String> nomes) {
        if (mac == null) {
            throw new IllegalArgumentException("telefone novo precisa do MAC");
        }
        ativoService.macLivre(mac, null);   // o MAC pode ser de um ativo de outro tipo (ou de unidade fora do acesso)
        AtivoVOs.CriarReq r = new AtivoVOs.CriarReq();
        String ramal = texto(c.get("ramal"), 20);
        FabricanteMac.Info oui = FabricanteMac.de(mac);
        String fabricante = texto(c.get("fabricante"), 255);
        r.setTipo("telefone");
        r.setMac(mac);
        r.setRamal(ramal);
        r.setFabricante(fabricante != null ? fabricante : oui == null ? null : oui.fabricante());
        r.setNome(Objects.requireNonNullElse(texto(c.get("nome"), 255), ramal != null ? "Ramal " + ramal : "Telefone " + mac));
        r.setModelo(texto(c.get("modelo"), 255));
        r.setNumeroSerie(texto(c.get("serie"), 100));
        r.setIp(texto(c.get("ip"), 64));
        r.setPatrimonio(texto(c.get("patrimonio"), 100));
        r.setObservacao(texto(c.get("observacao"), 2000));
        r.setDeptId(dept);
        List<ImportacaoVOs.Mudanca> m = new ArrayList<>();
        comparar(m, "Ramal", null, r.getRamal());
        comparar(m, "MAC", null, mac);
        comparar(m, "Fabricante", null, r.getFabricante());
        comparar(m, "Modelo", null, r.getModelo());
        comparar(m, "Número de série", null, r.getNumeroSerie());
        comparar(m, "IP", null, r.getIp());
        comparar(m, "Unidade", null, dept == null ? null : nomes.get(dept));
        comparar(m, "Patrimônio", null, r.getPatrimonio());
        comparar(m, "Situação", null, situacao == null ? null : SITUACOES.get(situacao));
        comparar(m, "Observação", null, r.getObservacao());
        plano.previa().getNovos().add(item(null, r.getNome(), m, null));
        plano.operacoes().add(new Operacao(r, situacao, null));
    }

    private void alterar(Plano plano, Map<String, String> c, AtivoDO a, String mac, String situacao, Long dept, Map<Long, String> nomes) {
        boolean manual = "manual".equals(a.getOrigem());
        AtivoVOs.AtualizarReq r = new AtivoVOs.AtualizarReq();
        r.setId(a.getId());
        List<ImportacaoVOs.Mudanca> m = new ArrayList<>();
        // célula em branco apaga ramal, patrimônio e observação; coluna que não está no arquivo não mexe em nada
        if (c.containsKey("ramal") && comparar(m, "Ramal", vazio(a.getRamal()), texto(c.get("ramal"), 20))) {
            r.setRamal(Objects.toString(texto(c.get("ramal"), 20), ""));
        }
        if (c.containsKey("patrimonio") && comparar(m, "Patrimônio", vazio(a.getPatrimonio()), texto(c.get("patrimonio"), 100))) {
            r.setPatrimonio(Objects.toString(texto(c.get("patrimonio"), 100), ""));
        }
        if (c.containsKey("observacao") && comparar(m, "Observação", vazio(a.getObservacao()), texto(c.get("observacao"), 2000))) {
            r.setObservacao(Objects.toString(texto(c.get("observacao"), 2000), ""));
        }
        // em branco: fica como está
        if (situacao != null && comparar(m, "Situação", SITUACOES.get(a.getSituacao()), SITUACOES.get(situacao))) {
            r.setSituacao(situacao);
        }
        if (dept != null && comparar(m, "Unidade", a.getDeptId() == null ? null : nomes.get(a.getDeptId()), nomes.get(dept))) {
            r.setDeptId(dept);
        }
        // o que vem do SNMP só muda no telefone cadastrado à mão ou pela descoberta de rede
        String[][] identidade = {
                {"Nome", "nome", a.getNome(), "255"}, {"Fabricante", "fabricante", a.getFabricante(), "255"},
                {"Modelo", "modelo", a.getModelo(), "255"}, {"Número de série", "serie", a.getNumeroSerie(), "100"},
                {"IP", "ip", a.getIp(), "64"}, {"MAC", "mac", a.getMac() == null ? null : a.getMac().toUpperCase(Locale.ROOT), "17"}};
        for (String[] f : identidade) {
            String novo = "mac".equals(f[1]) ? mac : texto(c.get(f[1]), Integer.parseInt(f[3]));
            if (novo == null || novo.equals(vazio(f[2]))) {
                continue;
            }
            if (!manual) {
                throw new IllegalArgumentException(f[0] + " deste telefone vem do SNMP e não muda pela planilha"
                        + " (mude só ramal, patrimônio, unidade, situação e observação)");
            }
            if ("mac".equals(f[1])) {
                ativoService.macLivre(novo, a.getId());
            }
            comparar(m, f[0], vazio(f[2]), novo);
            switch (f[1]) {
                case "nome" -> r.setNome(novo);
                case "fabricante" -> r.setFabricante(novo);
                case "modelo" -> r.setModelo(novo);
                case "serie" -> r.setNumeroSerie(novo);
                case "ip" -> r.setIp(novo);
                default -> r.setMac(novo);
            }
        }
        if (m.isEmpty()) {
            plano.previa().setSemMudanca(plano.previa().getSemMudanca() + 1);
            return;
        }
        plano.previa().getAlterados().add(item(a.getId(), rotulo(a.getNome(), a.getRamal(), a.getMac()), m, null));
        plano.operacoes().add(new Operacao(null, null, r));
    }

    // ======================================================================================= apoio

    static String situacao(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = Planilha.titulo(v);
        for (Map.Entry<String, String> e : SITUACOES.entrySet()) {
            if (t.equals(Planilha.titulo(e.getKey())) || t.equals(Planilha.titulo(e.getValue()))) {
                return e.getKey();
            }
        }
        throw new IllegalArgumentException("situação \"" + v + "\" não existe (use Em uso, Estoque, Manutenção ou Baixado)");
    }

    private static Long unidade(String v, Map<String, List<Long>> deptPorNome) {
        if (v == null || v.isBlank()) {
            return null;
        }
        List<Long> l = deptPorNome.getOrDefault(chave(v), List.of());
        if (l.size() != 1) {
            throw new IllegalArgumentException(l.isEmpty() ? "a unidade \"" + v.strip() + "\" não existe (confira o nome em Unidades de Monitoramento → Unidades e endereços)"
                    : "há mais de uma unidade chamada \"" + v.strip() + "\"");
        }
        return l.get(0);
    }

    private static Long numero(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            // o Excel pode mandar 123.0
            return (long) Double.parseDouble(v.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("ID \"" + v + "\" não é um número");
        }
    }

    private static String texto(String v, int max) {
        return InventarioAgenteService.limpar(v, max);
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String chave(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static String rotulo(String nome, String ramal, String mac) {
        StringBuilder b = new StringBuilder(nome == null ? "" : nome);
        if (ramal != null && !ramal.isBlank()) {
            b.append(" · ramal ").append(ramal);
        }
        if (mac != null && !mac.isBlank()) {
            b.append(" · ").append(mac);
        }
        return b.toString();
    }

    /** Registra a mudança se os valores diferem; devolve se diferem */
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
