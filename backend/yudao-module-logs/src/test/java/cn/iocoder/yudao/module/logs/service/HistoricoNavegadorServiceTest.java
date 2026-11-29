package cn.iocoder.yudao.module.logs.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HistoricoNavegadorServiceTest {

    private static final int LINK = 0x30000000;

    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private AuditoriaService auditoriaService;
    @Mock
    private CabecalhoRelatorioService cabecalhoService;
    @InjectMocks
    private HistoricoNavegadorService service;

    /** PNG de 1x1 pixel */
    private static final byte[] LOGO = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

    @TempDir
    Path pasta;

    private static long chrome(String quando) {
        LocalDateTime t = LocalDateTime.parse(quando);
        return ChronoUnit.MICROS.between(java.time.Instant.parse("1601-01-01T00:00:00Z"), t.atZone(ZoneId.of("America/Sao_Paulo")).toInstant());
    }

    /** Um History pequeno com as mesmas tabelas e colunas que o Chrome usa */
    private Path history() throws Exception {
        Path f = pasta.resolve("History");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + f); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE urls(id INTEGER PRIMARY KEY, url LONGVARCHAR, title LONGVARCHAR)");
            st.execute("CREATE TABLE visits(id INTEGER PRIMARY KEY, url INTEGER, visit_time INTEGER, transition INTEGER, visit_duration INTEGER)");
            st.execute("CREATE TABLE keyword_search_terms(keyword_id INTEGER, url_id INTEGER, term LONGVARCHAR)");
            st.execute("CREATE TABLE downloads(id INTEGER PRIMARY KEY, start_time INTEGER, target_path LONGVARCHAR, tab_url LONGVARCHAR, referrer LONGVARCHAR)");
            Object[][] urls = {
                    {1, "https://araraquara.1doc.com.br/b.php?pg=painel", "1Doc"},
                    {2, "https://www.google.com/search?q=uol", "uol - Pesquisa Google"},
                    {3, "https://www.uol.com.br/", "UOL & cia <notícias>"},
                    {4, "https://www.youtube.com/watch?v=abcdefghijk", "Casa na floresta \uD83C\uDFE0 - YouTube"},
                    {5, "https://www.google.com/maps/place/Vivi+Caf%C3%A9/@1,2,17z", "Vivi Café - Google Maps"}};
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO urls VALUES (?,?,?)")) {
                for (Object[] u : urls) {
                    ps.setInt(1, (Integer) u[0]);
                    ps.setString(2, (String) u[1]);
                    ps.setString(3, (String) u[2]);
                    ps.executeUpdate();
                }
            }
            st.execute("INSERT INTO keyword_search_terms VALUES (2, 2, 'uol')");
            Object[][] visitas = {{1, "2026-11-24T08:00:00"}, {2, "2026-11-24T08:03:00"}, {3, "2026-11-24T08:04:00"},
                    {4, "2026-11-24T10:00:00"}, {5, "2026-11-25T09:00:00"}, {1, "2026-11-25T09:04:00"}};
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO visits(url, visit_time, transition, visit_duration) VALUES (?,?,?,0)")) {
                for (Object[] v : visitas) {
                    ps.setInt(1, (Integer) v[0]);
                    ps.setLong(2, chrome((String) v[1]));
                    ps.setInt(3, LINK);
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO downloads(start_time, target_path, tab_url, referrer) VALUES (?,?,?,?)")) {
                ps.setLong(1, chrome("2026-11-24T08:01:00"));
                ps.setString(2, "C:\\Users\\x\\Downloads\\holerite novembro.pdf");
                ps.setString(3, "https://sistemarh.araraquara.sp.gov.br/holerite");
                ps.setString(4, "");
                ps.executeUpdate();
            }
        }
        return f;
    }

    private void pessoas() {
        AdminUserRespDTO pessoa = new AdminUserRespDTO();
        pessoa.setId(30L);
        pessoa.setUsername("emauricio");
        pessoa.setNickname("Eduardo Maurício");
        AdminUserRespDTO analista = new AdminUserRespDTO();
        analista.setId(1L);
        analista.setUsername("admin");
        analista.setNickname("Analista da TI");
        when(adminUserApi.getUser(30L)).thenReturn(pessoa);
        lenient().when(adminUserApi.getUser(1L)).thenReturn(analista);
    }

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static long temporarios() throws Exception {
        try (Stream<Path> s = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return s.filter(p -> p.getFileName().toString().startsWith("coti-historico-")).count();
        }
    }

    @Test
    void geraOPdfComCabecalhoHashAuditaEApagaACopia() throws Exception {
        pessoas();
        when(cabecalhoService.obter()).thenReturn(new CabecalhoRelatorioService.Cabecalho("Prefeitura de Teste",
                "Gerência de TI", "Rua X, 1", LOGO, "image/png"));
        byte[] arquivo = Files.readAllBytes(history());
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(arquivo));
        long antes = temporarios();

        HistoricoNavegadorService.Relatorio r = service.gerar(new ByteArrayInputStream(arquivo), "History",
                new HistoricoNavegadorService.Pedido(30L, "172.21.9.178", "Profile 3", null, null,
                        List.of("gov.br", "1doc.com.br"), false), 1L);

        assertEquals(antes, temporarios(), "a cópia temporária do History tem que ser apagada");
        assertTrue(r.arquivo().startsWith("Relatorio_Acessos_emauricio_"));
        assertEquals("%PDF", new String(r.pdf(), 0, 4));
        String t = texto(r.pdf());
        assertTrue(t.contains("Eduardo Maurício"), t);
        assertTrue(t.contains("172.21.9.178"));
        assertTrue(t.contains(sha.substring(0, 16)), "o começo do SHA-256 vai no rodapé");
        assertFalse(t.contains("Origem dos dados"), "a seção 8 saiu do relatório");
        assertTrue(t.contains("Prefeitura de Teste"));
        assertTrue(t.contains("Gerência de TI"));
        assertTrue(t.contains("DOCUMENTO RESTRITO"));
        assertTrue(t.contains("Página 1 de"));
        assertTrue(t.contains("UOL & cia") || t.contains("uol.com.br"));
        // a seção 8 lista todos os links com o título, então o vídeo e o local do mapa aparecem nela
        assertTrue(t.contains("Casa na floresta"));
        assertTrue(t.contains("Vivi Café"));
        // sem o detalhamento, o nome do arquivo baixado continua de fora
        assertFalse(t.contains("holerite"));
        assertTrue(t.contains("PDF"), "sem o detalhamento, o download mostra só o tipo do arquivo");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> d = ArgumentCaptor.forClass(Map.class);
        verify(auditoriaService).registrar(eq("logs.navegacao.historico_navegador"), eq(1L), isNull(), d.capture());
        assertEquals("emauricio", d.getValue().get("usuario"));
        assertEquals(sha, d.getValue().get("sha256"));
        assertEquals(false, d.getValue().get("detalhamento"));
    }

    @Test
    void comDetalhamentoMostraLocalEArquivoESitesDoPeriodoComHorarios() throws Exception {
        pessoas();
        byte[] arquivo = Files.readAllBytes(history());

        HistoricoNavegadorService.Relatorio r = service.gerar(new ByteArrayInputStream(arquivo), "History",
                new HistoricoNavegadorService.Pedido(30L, null, null, LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 24),
                        List.of("gov.br", "1doc.com.br"), true), 1L);

        String t = texto(r.pdf());
        assertTrue(t.contains("holerite novembro.pdf"), t);
        // todos os links do dia, com data e hora
        assertTrue(t.contains("Sites acessados no período"));
        assertTrue(t.contains("24/11/2026 08:04:00"), "a visita ao UOL");
        assertTrue(t.contains("24/11/2026 10:00:00"), "a visita ao YouTube");
        assertTrue(t.contains("https://www.uol.com.br/"));
        // só o dia 24: o Maps (dia 25) não entra
        assertFalse(t.contains("Vivi Café"));
    }

    private static final HistoricoNavegadorService.Contexto CTX = new HistoricoNavegadorService.Contexto(30L, "172.21.9.178",
            "Profile 3", List.of("gov.br", "1doc.com.br"));

    @Test
    void abrirDevolveOsLinksComHorariosDoMaisRecenteEAudita() throws Exception {
        pessoas();
        byte[] arquivo = Files.readAllBytes(history());

        HistoricoNavegadorService.Abertura a = service.abrir(new ByteArrayInputStream(arquivo), "History", CTX, 1L);

        assertEquals(6, a.visitas());
        assertEquals("2026-11-25 09:04:00", a.lista().get(0).momento());
        assertEquals("https://araraquara.1doc.com.br/b.php?pg=painel", a.lista().get(0).url());
        assertEquals("Sistemas institucionais", a.lista().get(0).categoria());
        assertEquals("2026-11-24 08:00:00", a.primeira());
        // 08:00 → 08:03: 3 minutos para o 1Doc
        assertEquals(180, a.lista().get(5).segundos());
        assertEquals(1, a.downloads().size());
        verify(auditoriaService).registrar(eq("logs.navegacao.historico_consulta"), eq(1L), isNull(), any());
    }

    @Test
    void exportarFiltraODiaEOTexto() throws Exception {
        pessoas();
        byte[] arquivo = Files.readAllBytes(history());

        List<cn.iocoder.yudao.framework.excel.core.util.Planilha.Aba> abas = service.planilha(new ByteArrayInputStream(arquivo),
                "History", CTX, LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 24), "uol", 1L);

        // no dia 24: a pesquisa "uol" e a página do UOL
        assertEquals(2, abas.get(0).linhas().size());
        assertEquals(List.of("google.com", "uol.com.br"), abas.get(1).linhas().stream().map(l -> l.get(0)).sorted().toList());
        verify(auditoriaService).registrar(eq("logs.navegacao.historico_exportar"), eq(1L), isNull(), any());
    }

    @Test
    void recusaOQueNaoEhHistoryEApagaACopiaMesmoAssim() throws Exception {
        pessoas();
        long antes = temporarios();
        InputStream qualquer = new ByteArrayInputStream("não sou um banco".getBytes());

        ServiceException e = assertThrows(ServiceException.class, () -> service.gerar(qualquer, "x.txt",
                new HistoricoNavegadorService.Pedido(30L, null, null, null, null, List.of(), false), 1L));

        assertTrue(e.getMessage().contains("History"), e.getMessage());
        assertEquals(antes, temporarios());
        verify(auditoriaService, never()).registrar(any(), any(), any(), any());
    }

}
