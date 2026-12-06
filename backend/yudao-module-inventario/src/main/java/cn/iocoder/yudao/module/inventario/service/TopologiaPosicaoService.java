package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.TopologiaVOs;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.TOPOLOGIA_INVALIDA;

/**
 * Posições arrumadas à mão no desenho da topologia de uma unidade (cmdb.topologia_posicao). Arrastar grava só a posição;
 * as ligações continuam vindo do SNMP. Quem não tem posição entra na arrumação automática da tela.
 */
@Service
public class TopologiaPosicaoService {

    static final int MAX_LINHAS = 5000;
    /** Coordenada fora disso é erro de digitação na planilha: o desenho sumiria da tela */
    static final double LIMITE = 1_000_000;
    private static final Pattern CHAVE = Pattern.compile(
            "^(link)$|^a:(\\d{1,18})$|^g:(\\d{1,18}):([a-z_]{1,40})$|^d:(\\d{1,18}):([0-9A-Fa-f]{2}(?:[:-][0-9A-Fa-f]{2}){5})$");
    private static final Map<String, String> TITULOS = Map.of("chave", "chave", "elemento", "elemento", "x", "x", "y", "y");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private TopologiaService topologiaService;
    @Resource
    private AuditoriaService auditoriaService;

    /** As posições salvas da unidade */
    public List<TopologiaVOs.Posicao> listar(Long deptId) {
        return jdbcTemplate.query("SELECT chave, x, y FROM cmdb.topologia_posicao WHERE dept_id = ? ORDER BY chave",
                (rs, i) -> new TopologiaVOs.Posicao(rs.getString("chave"), rs.getDouble("x"), rs.getDouble("y")), deptId);
    }

    /** Grava as posições arrastadas (só as que vieram; as outras ficam como estão) */
    @Transactional(rollbackFor = Exception.class)
    public void salvar(TopologiaVOs.SalvarPosicoes pedido, Long userId) {
        List<Object[]> lote = new ArrayList<>();
        for (TopologiaVOs.Posicao p : pedido.getPosicoes()) {
            String chave = chave(p.getChave());
            if (chave == null) {
                throw exception(TOPOLOGIA_INVALIDA, "elemento \"" + p.getChave() + "\" desconhecido");
            }
            lote.add(new Object[]{pedido.getDeptId(), chave, coordenada(p.getX()), coordenada(p.getY()), userId});
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO cmdb.topologia_posicao (dept_id, chave, x, y, atualizado_por) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (dept_id, chave) DO UPDATE SET x = EXCLUDED.x, y = EXCLUDED.y,
                    atualizado_por = EXCLUDED.atualizado_por, atualizado_em = now()""", lote);
    }

    /** "Reorganizar": a unidade volta inteira para a arrumação automática */
    @Transactional(rollbackFor = Exception.class)
    public int reorganizar(Long deptId, Long userId) {
        int n = jdbcTemplate.update("DELETE FROM cmdb.topologia_posicao WHERE dept_id = ?", deptId);
        auditoriaService.registrar("inventario.topologia_reorganizada", userId, null, Map.of("deptId", deptId, "posicoes", n));
        return n;
    }

    // ================================================================================================ planilha

    public List<Planilha.Aba> exportar(Long deptId, Long userId) {
        Map<String, String> nomes = nomes(topologiaService.unidade(deptId));
        List<List<Object>> linhas = listar(deptId).stream()
                .map(p -> Arrays.<Object>asList(p.getChave(), nomes.getOrDefault(p.getChave(), "(fora do mapa agora)"), p.getX(), p.getY()))
                .collect(Collectors.toList());
        auditoriaService.registrar("relatorio.exportado", userId, null, Map.of("relatorio", "inventario_topologia_posicoes",
                "deptId", deptId, "linhas", linhas.size()));
        return List.of(new Planilha.Aba("Posições", List.of("Chave", "Elemento", "X", "Y"), linhas));
    }

    private record Plano(List<TopologiaVOs.Posicao> gravar, ImportacaoVOs.Previa previa) {
    }

    public ImportacaoVOs.Previa analisar(Long deptId, InputStream arquivo) {
        return planejar(deptId, arquivo).previa();
    }

    /** Refaz a análise e aplica; só voltam para a arrumação automática as ausentes indicadas em {@code removerIds} */
    @Transactional(rollbackFor = Exception.class)
    public ImportacaoVOs.Resultado importar(Long deptId, InputStream arquivo, Collection<Long> removerIds, Long userId) {
        Plano p = planejar(deptId, arquivo);
        TopologiaVOs.SalvarPosicoes s = new TopologiaVOs.SalvarPosicoes();
        s.setDeptId(deptId);
        s.setPosicoes(p.gravar());
        salvar(s, userId);
        Set<Long> remover = removerIds == null ? Set.of() : p.previa().getAusentes().stream().map(ImportacaoVOs.Item::getId)
                .filter(removerIds::contains).collect(Collectors.toSet());
        remover.forEach(id -> jdbcTemplate.update("DELETE FROM cmdb.topologia_posicao WHERE id = ? AND dept_id = ?", id, deptId));
        ImportacaoVOs.Resultado r = new ImportacaoVOs.Resultado();
        r.setAdicionados(p.previa().getNovos().size());
        r.setAtualizados(p.previa().getAlterados().size());
        r.setRemovidos(remover.size());
        r.setSemMudanca(p.previa().getSemMudanca());
        r.setRecusados(p.previa().getRecusados());
        auditoriaService.registrar("inventario.importar_topologia_posicoes", userId, null, Map.of("deptId", deptId,
                "adicionados", r.getAdicionados(), "atualizados", r.getAtualizados(), "removidos", r.getRemovidos(),
                "recusados", r.getRecusados()));
        return r;
    }

    private Plano planejar(Long deptId, InputStream arquivo) {
        List<Planilha.Linha> linhas;
        try {
            linhas = Planilha.ler(arquivo, TITULOS, "chave", MAX_LINHAS + 1);
        } catch (IOException e) {
            throw exception(TOPOLOGIA_INVALIDA, "envie um arquivo .xlsx com as colunas Chave, X e Y (o da exportação das posições)");
        }
        if (linhas.isEmpty() || linhas.size() > MAX_LINHAS) {
            throw exception(TOPOLOGIA_INVALIDA, linhas.isEmpty() ? "o arquivo não tem nenhuma linha preenchida" : "o limite é de " + MAX_LINHAS + " linhas");
        }
        Map<String, String> nomes = nomes(topologiaService.unidade(deptId));
        Map<String, Long> ids = new HashMap<>();
        Map<String, double[]> atuais = new HashMap<>();
        jdbcTemplate.query("SELECT id, chave, x, y FROM cmdb.topologia_posicao WHERE dept_id = ?", (RowCallbackHandler) rs -> {
            ids.put(rs.getString("chave"), rs.getLong("id"));
            atuais.put(rs.getString("chave"), new double[]{rs.getDouble("x"), rs.getDouble("y")});
        }, deptId);
        Plano plano = new Plano(new ArrayList<>(), new ImportacaoVOs.Previa());
        Set<String> vistas = new HashSet<>();
        for (Planilha.Linha l : linhas) {
            try {
                String bruta = l.campos().get("chave");
                String chave = chave(bruta);
                if (chave == null) {
                    throw new IllegalArgumentException("chave inválida \"" + bruta + "\" (use a da exportação, como a:123)");
                }
                vistas.add(chave);   // linha recusada também conta como presente: erro de digitação não vira remoção
                if (!nomes.containsKey(chave)) {
                    throw new IllegalArgumentException(chave + " não está no mapa desta unidade agora");
                }
                if (plano.gravar().stream().anyMatch(x -> x.getChave().equals(chave))) {
                    throw new IllegalArgumentException(chave + " aparece mais de uma vez no arquivo");
                }
                double x = numero(l.campos().get("x"), "X");
                double y = numero(l.campos().get("y"), "Y");
                double[] atual = atuais.get(chave);
                List<ImportacaoVOs.Mudanca> mudancas = new ArrayList<>();
                if (atual == null || Math.abs(atual[0] - x) > 0.05 || Math.abs(atual[1] - y) > 0.05) {
                    mudancas.add(new ImportacaoVOs.Mudanca("Posição", atual == null ? null : texto(atual[0], atual[1]), texto(x, y)));
                }
                if (mudancas.isEmpty()) {
                    plano.previa().setSemMudanca(plano.previa().getSemMudanca() + 1);
                    continue;
                }
                ImportacaoVOs.Item item = item(ids.get(chave), nomes.get(chave), mudancas, null);
                (atual == null ? plano.previa().getNovos() : plano.previa().getAlterados()).add(item);
                plano.gravar().add(new TopologiaVOs.Posicao(chave, x, y));
            } catch (IllegalArgumentException | ServiceException e) {
                plano.previa().setRecusados(plano.previa().getRecusados() + 1);
                if (plano.previa().getErros().size() < 100) {
                    plano.previa().getErros().add("Linha " + l.numero() + ": " + e.getMessage());
                }
            }
        }
        ids.forEach((chave, id) -> {
            if (!vistas.contains(chave)) {
                plano.previa().getAusentes().add(item(id, nomes.getOrDefault(chave, chave + " (fora do mapa agora)"), List.of(),
                        "Volta para a arrumação automática."));
            }
        });
        return plano;
    }

    // ================================================================================================ apoio

    /**
     * Chave do elemento no formato gravado (MAC em maiúsculas com dois-pontos), ou null quando não é de nenhum elemento
     * do desenho.
     */
    static String chave(String s) {
        if (s == null) {
            return null;
        }
        Matcher m = CHAVE.matcher(s.trim());
        if (!m.matches()) {
            return null;
        }
        if (m.group(1) != null) {
            return "link";
        }
        if (m.group(2) != null) {
            return "a:" + Long.parseLong(m.group(2));
        }
        if (m.group(3) != null) {
            return "g:" + Long.parseLong(m.group(3)) + ":" + m.group(4);
        }
        return "d:" + Long.parseLong(m.group(5)) + ":" + m.group(6).toUpperCase(Locale.ROOT).replace('-', ':');
    }

    /** Os elementos que o desenho da unidade tem agora, com o nome que aparece na prévia e na planilha */
    static Map<String, String> nomes(TopologiaVOs.Topologia t) {
        Map<String, String> r = new LinkedHashMap<>();
        r.put("link", "Link principal" + (t.getLink() != null && t.getLink().getOrigem() != null ? " · " + t.getLink().getOrigem() : ""));
        Map<Long, String> porId = new HashMap<>();
        t.getNos().forEach(n -> porId.put(n.getId(), n.getNome()));
        for (TopologiaVOs.No n : t.getNos()) {
            r.put("a:" + n.getId(), n.getNome());
            if (n.getPaiId() != null && porId.containsKey(n.getPaiId())) {
                r.putIfAbsent("g:" + n.getPaiId() + ":" + n.getTipo(),
                        "Grupo " + ImpactoService.TIPOS.getOrDefault(n.getTipo(), n.getTipo()) + " em " + porId.get(n.getPaiId()));
            }
        }
        for (TopologiaVOs.Desconhecido d : t.getDesconhecidos()) {
            r.putIfAbsent("g:" + d.getSwitchId() + ":desconhecidos", "Desconhecidos em " + d.getSwitchNome());
            r.put("d:" + d.getSwitchId() + ":" + d.getMac(), "Desconhecido " + d.getMac() + " em " + d.getSwitchNome());
        }
        return r;
    }

    static double coordenada(Double v) {
        if (v == null || v.isNaN() || v.isInfinite() || Math.abs(v) > LIMITE) {
            throw exception(TOPOLOGIA_INVALIDA, "posição fora do desenho");
        }
        return Math.round(v * 10) / 10.0;
    }

    /** Número da planilha: aceita vírgula decimal ("120,5") */
    static double numero(String v, String campo) {
        try {
            double d = Double.parseDouble(v == null ? "" : v.trim().replace(',', '.'));
            if (Double.isNaN(d) || Double.isInfinite(d) || Math.abs(d) > LIMITE) {
                throw new NumberFormatException();
            }
            return Math.round(d * 10) / 10.0;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(campo + " inválido \"" + v + "\" (use um número, como 120 ou -35,5)");
        }
    }

    private static String texto(double x, double y) {
        return String.format(Locale.ROOT, "x %.1f · y %.1f", x, y).replace('.', ',');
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
