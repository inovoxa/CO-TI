package cn.iocoder.yudao.module.logs.service;

import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.logs.dominio.AnaliseHistorico;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.logs.enums.ErrorCodeConstants.HISTORICO_INVALIDO;

/**
 * Logs → Navegação → Analisar histórico do navegador: lê o arquivo History de um perfil do Chrome (ou do Edge, que usa o
 * mesmo formato) e devolve o Relatório Executivo de Acessos em PDF.
 *
 * <p>O arquivo não fica guardado: vai para uma cópia temporária só para o SQLite conseguir abrir, e a cópia é apagada no
 * fim, com erro ou sem. O SHA-256 é calculado na entrada e sai no relatório, para quem guardou o original conferir a
 * integridade. Quem gerou, sobre quem e o hash vão para a auditoria.
 */
@Slf4j
@Service
public class HistoricoNavegadorService {

    /** Chrome conta microssegundos desde 01/01/1601 (UTC) */
    private static final Instant EPOCA_CHROME = Instant.parse("1601-01-01T00:00:00Z");
    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final byte[] CABECALHO_SQLITE = "SQLite format 3\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final int ITENS_POR_LISTA = 12;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private AuditoriaService auditoriaService;
    @Resource
    private CabecalhoRelatorioService cabecalhoService;

    /** O que a tela manda junto com o arquivo */
    public record Pedido(Long usuarioId, String estacao, String perfil, LocalDate de, LocalDate ate,
                         List<String> institucionais, boolean detalhamento) {
    }

    public record Relatorio(byte[] pdf, String arquivo) {
    }

    /** Dados do arquivo recebido, que vão para o relatório e para a auditoria */
    public record Origem(String nome, long bytes, String sha256, LocalDateTime recebidoEm) {
    }

    /** Quem é a pessoa do histórico e onde: entra no relatório e na auditoria */
    public record Contexto(Long usuarioId, String estacao, String perfil, List<String> institucionais) {
    }

    /** O que a tela recebe ao abrir o arquivo: as visitas já classificadas, da mais recente para a mais antiga */
    public record Abertura(Origem origem, String pessoa, String login, String primeira, String ultima,
                           long visitas, long redirecionamentos, List<VisitaVO> lista, List<DownloadVO> downloads) {
    }

    /** Uma visita para a tela; o momento vai como texto (AAAA-MM-DD HH:mm:ss) no horário de Brasília */
    public record VisitaVO(String momento, String titulo, String url, String dominio, String categoria, String grupo,
                           long segundos, boolean redirecionamento) {
    }

    public record DownloadVO(String momento, String arquivo, String site) {
    }

    /** Lido do arquivo, antes de qualquer filtro */
    private record Carga(Origem origem, List<AnaliseHistorico.Visita> visitas, List<AnaliseHistorico.Download> downloads) {
    }

    static final int MAX_VISITAS = 300_000;
    private static final DateTimeFormatter MOMENTO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Abre o arquivo para consultar na tela (links com horários, sites, dia e período). Fica na auditoria. */
    public Abertura abrir(InputStream arquivo, String nomeArquivo, Contexto ctx, Long quem) {
        AdminUserRespDTO pessoa = pessoa(ctx.usuarioId());
        Carga carga = carregar(arquivo, nomeArquivo);
        List<AnaliseHistorico.VisitaAnalisada> det = AnaliseHistorico.detalhar(carga.visitas(), institucionais(ctx.institucionais()));
        List<VisitaVO> lista = det.stream().map(v -> new VisitaVO(v.momento().format(MOMENTO), v.titulo(), v.url(), v.dominio(),
                v.categoria().rotulo(), v.categoria().grupo().name().toLowerCase(Locale.ROOT), v.segundos(), v.redirecionamento())).toList();
        String primeira = det.isEmpty() ? null : det.get(det.size() - 1).momento().format(MOMENTO);
        String ultima = det.isEmpty() ? null : det.get(0).momento().format(MOMENTO);
        long redirecionamentos = det.stream().filter(AnaliseHistorico.VisitaAnalisada::redirecionamento).count();
        List<DownloadVO> downloads = carga.downloads().stream()
                .sorted(Comparator.comparing(AnaliseHistorico.Download::momento).reversed())
                .map(d -> new DownloadVO(d.momento().format(MOMENTO), d.arquivo(), d.site())).toList();
        auditar("logs.navegacao.historico_consulta", ctx, pessoa, carga.origem(), Map.of("visitas", lista.size()), quem);
        return new Abertura(carga.origem(), pessoa.getNickname(), pessoa.getUsername(), primeira, ultima, lista.size(),
                redirecionamentos, lista, downloads);
    }

    /** Planilha das visitas do filtro (dia ou período e texto), com a aba dos sites. Só Administrador (regra das planilhas). */
    public List<Planilha.Aba> planilha(InputStream arquivo, String nomeArquivo, Contexto ctx, LocalDate de, LocalDate ate,
                                       String texto, Long quem) {
        AdminUserRespDTO pessoa = pessoa(ctx.usuarioId());
        Carga carga = carregar(arquivo, nomeArquivo);
        String t = vazio(texto) == null ? null : texto.strip().toLowerCase(Locale.ROOT);
        List<AnaliseHistorico.VisitaAnalisada> det = AnaliseHistorico.detalhar(carga.visitas(), institucionais(ctx.institucionais()))
                .stream().filter(v -> !v.redirecionamento())
                .filter(v -> (de == null || !v.momento().toLocalDate().isBefore(de)) && (ate == null || !v.momento().toLocalDate().isAfter(ate)))
                .filter(v -> t == null || (java.util.Objects.toString(v.titulo(), "") + " " + v.url()).toLowerCase(Locale.ROOT).contains(t))
                .toList();
        List<List<Object>> visitas = new ArrayList<>();
        Map<String, long[]> sites = new LinkedHashMap<>();
        Map<String, String> categoriaSite = new LinkedHashMap<>();
        for (AnaliseHistorico.VisitaAnalisada v : det) {
            visitas.add(new ArrayList<>(Arrays.asList(Planilha.dataHora(v.momento()), v.titulo(), v.url(), v.dominio(),
                    v.categoria().rotulo(), Math.round(v.segundos() / 60.0))));
            long[] acc = sites.computeIfAbsent(v.dominio(), k -> new long[2]);
            acc[0]++;
            acc[1] += v.segundos();
            categoriaSite.putIfAbsent(v.dominio(), v.categoria().rotulo());
        }
        List<List<Object>> porSite = new ArrayList<>();
        sites.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]))
                .forEach(e -> porSite.add(new ArrayList<>(Arrays.asList(e.getKey(), categoriaSite.get(e.getKey()),
                        e.getValue()[0], Math.round(e.getValue()[1] / 60.0)))));
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("periodo", (de == null ? "início" : data(de)) + " a " + (ate == null ? "fim" : data(ate)));
        if (t != null) {
            extra.put("texto", t);
        }
        extra.put("visitas", visitas.size());
        auditar("logs.navegacao.historico_exportar", ctx, pessoa, carga.origem(), extra, quem);
        return List.of(new Planilha.Aba("Visitas", List.of("Data/hora", "Título", "Endereço", "Site", "Categoria", "Tempo estimado (min)"), visitas),
                new Planilha.Aba("Sites", List.of("Site", "Categoria", "Visitas", "Tempo estimado (min)"), porSite));
    }

    public Relatorio gerar(InputStream arquivo, String nomeArquivo, Pedido p, Long quemGera) {
        if (p.de() != null && p.ate() != null && p.ate().isBefore(p.de())) {
            throw exception(HISTORICO_INVALIDO, "o fim do período é antes do início");
        }
        AdminUserRespDTO pessoa = pessoa(p.usuarioId());
        AdminUserRespDTO analista = quemGera == null ? null : adminUserApi.getUser(quemGera);
        Carga carga = carregar(arquivo, nomeArquivo);
        Origem origem = carga.origem();
        List<String> institucionais = institucionais(p.institucionais());
        AnaliseHistorico.Resultado r = AnaliseHistorico.analisar(carga.visitas(), carga.downloads(), p.de(), p.ate(),
                institucionais, ITENS_POR_LISTA);
        if (r.consideradas() == 0) {
            throw exception(HISTORICO_INVALIDO, "nenhuma visita no período escolhido; o arquivo vai de "
                    + data(r.primeiraNoArquivo()) + " a " + data(r.ultimaNoArquivo()));
        }
        RelatorioHistoricoHtml.Dados dados = new RelatorioHistoricoHtml.Dados(pessoa.getNickname(), pessoa.getUsername(),
                vazio(p.estacao()), vazio(p.perfil()), institucionais, p.detalhamento(),
                analista == null ? null : analista.getNickname(), origem, r,
                cabecalhoService == null ? null : cabecalhoService.obter());
        byte[] pdf = Pdf.gerar(RelatorioHistoricoHtml.montar(dados));
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("periodo", data(r.de()) + " a " + data(r.ate()));
        extra.put("visitas", r.consideradas());
        extra.put("detalhamento", p.detalhamento());
        auditar("logs.navegacao.historico_navegador", new Contexto(p.usuarioId(), p.estacao(), p.perfil(), institucionais),
                pessoa, origem, extra, quemGera);
        String nome = "Relatorio_Acessos_" + pessoa.getUsername().replaceAll("[^A-Za-z0-9._-]", "_") + "_"
                + origem.recebidoEm().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".pdf";
        return new Relatorio(pdf, nome);
    }

    private AdminUserRespDTO pessoa(Long usuarioId) {
        if (usuarioId == null) {
            throw exception(HISTORICO_INVALIDO, "escolha a pessoa a quem o histórico pertence");
        }
        AdminUserRespDTO pessoa = adminUserApi.getUser(usuarioId);
        if (pessoa == null) {
            throw exception(HISTORICO_INVALIDO, "pessoa não encontrada");
        }
        return pessoa;
    }

    private static List<String> institucionais(List<String> lista) {
        return lista == null ? List.of() : lista.stream().map(String::strip).filter(x -> !x.isEmpty()).distinct().toList();
    }

    /** Cópia temporária só para o SQLite abrir; apagada no fim, com erro ou sem */
    private static Carga carregar(InputStream arquivo, String nomeArquivo) {
        Path temporario = null;
        try {
            temporario = Files.createTempFile("coti-historico-", ".sqlite");
            Origem origem = copiar(arquivo, nomeArquivo, temporario);
            List<AnaliseHistorico.Visita> visitas = new ArrayList<>();
            List<AnaliseHistorico.Download> downloads = new ArrayList<>();
            ler(temporario, visitas, downloads);
            if (visitas.isEmpty()) {
                throw exception(HISTORICO_INVALIDO, "o arquivo não tem nenhuma visita registrada");
            }
            if (visitas.size() > MAX_VISITAS) {
                throw exception(HISTORICO_INVALIDO, "o arquivo tem mais de " + MAX_VISITAS + " visitas");
            }
            return new Carga(origem, visitas, downloads);
        } catch (IOException e) {
            throw exception(HISTORICO_INVALIDO, "não foi possível ler o arquivo enviado");
        } finally {
            apagar(temporario);
        }
    }

    /** Grava a cópia temporária calculando o SHA-256 no caminho; recusa o que não é banco SQLite */
    private static Origem copiar(InputStream arquivo, String nome, Path destino) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        long bytes;
        try (DigestInputStream entrada = new DigestInputStream(arquivo, sha); OutputStream saida = Files.newOutputStream(destino)) {
            bytes = entrada.transferTo(saida);
        }
        byte[] inicio = new byte[CABECALHO_SQLITE.length];
        try (InputStream c = Files.newInputStream(destino)) {
            if (c.readNBytes(inicio, 0, inicio.length) < inicio.length || !Arrays.equals(inicio, CABECALHO_SQLITE)) {
                throw exception(HISTORICO_INVALIDO, "este não é o arquivo History do Chrome (envie o arquivo chamado History, "
                        + "sem extensão, da pasta do perfil)");
            }
        }
        return new Origem(nome == null || nome.isBlank() ? "History" : nome, bytes, HexFormat.of().formatHex(sha.digest()),
                LocalDateTime.now(FUSO).truncatedTo(ChronoUnit.SECONDS));
    }

    private static void ler(Path banco, List<AnaliseHistorico.Visita> visitas, List<AnaliseHistorico.Download> downloads) {
        SQLiteConfig cfg = new SQLiteConfig();
        cfg.setReadOnly(true);
        try (Connection c = cfg.createConnection("jdbc:sqlite:" + banco.toAbsolutePath()); Statement st = c.createStatement()) {
            st.setQueryTimeout(120);
            Set<String> tabelas = new HashSet<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'")) {
                while (rs.next()) {
                    tabelas.add(rs.getString(1).toLowerCase(Locale.ROOT));
                }
            }
            if (!tabelas.contains("visits") || !tabelas.contains("urls")) {
                throw exception(HISTORICO_INVALIDO, "o arquivo é um banco SQLite, mas não o histórico do Chrome (faltam as tabelas de visitas)");
            }
            String termo = tabelas.contains("keyword_search_terms")
                    ? "(SELECT k.term FROM keyword_search_terms k WHERE k.url_id = u.id LIMIT 1)" : "NULL";
            try (ResultSet rs = st.executeQuery("SELECT v.visit_time, u.url, u.title, v.transition, " + termo
                    + " FROM visits v JOIN urls u ON u.id = v.url WHERE v.visit_time > 0")) {
                while (rs.next()) {
                    visitas.add(new AnaliseHistorico.Visita(momento(rs.getLong(1)), rs.getString(2), rs.getString(3),
                            rs.getInt(4), rs.getString(5)));
                }
            }
            if (tabelas.contains("downloads")) {
                try (ResultSet rs = st.executeQuery("SELECT start_time, target_path, tab_url, referrer FROM downloads WHERE start_time > 0")) {
                    while (rs.next()) {
                        String site = rs.getString(3) == null || rs.getString(3).isBlank() ? rs.getString(4) : rs.getString(3);
                        downloads.add(new AnaliseHistorico.Download(momento(rs.getLong(1)), nomeDoArquivo(rs.getString(2)),
                                site == null ? null : cn.iocoder.yudao.module.logs.dominio.CategoriaSite.dominio(site)));
                    }
                }
            }
        } catch (SQLException e) {
            log.warn("[historico] falha ao ler o banco: {}", e.getMessage());
            throw exception(HISTORICO_INVALIDO, "não foi possível ler o banco; copie o arquivo History com o Chrome fechado");
        }
    }

    static LocalDateTime momento(long microsDesde1601) {
        return EPOCA_CHROME.plus(microsDesde1601, ChronoUnit.MICROS).atZone(FUSO).toLocalDateTime();
    }

    /** C:\Users\x\Downloads\relatorio.pdf → relatorio.pdf (o Chrome grava o caminho do Windows) */
    static String nomeDoArquivo(String caminho) {
        if (caminho == null || caminho.isBlank()) {
            // download cancelado ou que o Chrome não chegou a gravar
            return null;
        }
        String c = caminho.replace('\\', '/');
        return c.substring(c.lastIndexOf('/') + 1);
    }

    private void auditar(String acao, Contexto ctx, AdminUserRespDTO pessoa, Origem o, Map<String, Object> extra, Long quem) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("usuarioId", pessoa.getId());
        d.put("usuario", pessoa.getUsername());
        if (vazio(ctx.estacao()) != null) {
            d.put("estacao", vazio(ctx.estacao()));
        }
        if (vazio(ctx.perfil()) != null) {
            d.put("perfil", vazio(ctx.perfil()));
        }
        d.put("arquivo", o.nome());
        d.put("bytes", o.bytes());
        d.put("sha256", o.sha256());
        d.putAll(extra);
        auditoriaService.registrar(acao, quem, null, d);
    }

    private static void apagar(Path temporario) {
        if (temporario == null) {
            return;
        }
        for (String sufixo : List.of("", "-journal", "-wal", "-shm")) {
            Path f = temporario.resolveSibling(temporario.getFileName() + sufixo);
            try {
                Files.deleteIfExists(f);
            } catch (IOException e) {
                // não deve acontecer (o banco já foi fechado); se acontecer, o arquivo some ao reiniciar o sistema
                log.error("[historico] não foi possível apagar a cópia temporária {}", f, e);
                f.toFile().deleteOnExit();
            }
        }
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String data(Object d) {
        if (d == null) {
            return "?";
        }
        LocalDate x = d instanceof LocalDateTime t ? t.toLocalDate() : (LocalDate) d;
        return x.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

}
