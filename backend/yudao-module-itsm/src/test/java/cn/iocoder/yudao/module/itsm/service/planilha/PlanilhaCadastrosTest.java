package cn.iocoder.yudao.module.itsm.service.planilha;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.CadastroVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.SlaVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.CategoriaDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.FeriadoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.OrigemDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.CategoriaMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.OrigemMapper;
import cn.iocoder.yudao.module.itsm.service.CadastroService;
import cn.iocoder.yudao.module.itsm.service.SlaService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PlanilhaCadastrosTest {

    /** Planilha montada pelo mesmo gerador do Exportar */
    private static ByteArrayInputStream arquivo(List<String> colunas, List<List<Object>> linhas) {
        return new ByteArrayInputStream(Planilha.gerar(List.of(new Planilha.Aba("Aba", colunas, linhas))));
    }

    private static List<Object> linha(Object... valores) {
        return new ArrayList<>(java.util.Arrays.asList(valores));
    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    class Origens {

        @Mock
        private CadastroService cadastroService;
        @Mock
        private OrigemMapper origemMapper;
        @Mock
        private AuditoriaService auditoriaService;
        @Spy
        private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        @InjectMocks
        private PlanilhaOrigens planilha;

        private final List<OrigemDO> cadastradas = List.of(
                OrigemDO.builder().id(1L).nome("Telefone").padraoPortal(false).padraoEmail(false).ativo(true).build(),
                OrigemDO.builder().id(2L).nome("Portal").padraoPortal(true).padraoEmail(false).ativo(true).build(),
                OrigemDO.builder().id(3L).nome("Fax").padraoPortal(false).padraoEmail(false).ativo(false).build());

        @Test
        void exportadoEReimportadoNaoMudaNada() {
            when(cadastroService.listarOrigens(false)).thenReturn(cadastradas);
            Planilha.Aba aba = planilha.planilha().get(0);

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(aba.colunas(), aba.linhas()));

            assertEquals(3, p.getSemMudanca());
            assertTrue(p.getNovos().isEmpty() && p.getAlterados().isEmpty() && p.getAusentes().isEmpty());
            assertEquals(0, p.getRecusados());
        }

        @Test
        void mostraNovaAlteradaEAusenteSemGravar() {
            when(cadastroService.listarOrigens(false)).thenReturn(cadastradas);

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(PlanilhaOrigens.COLUNAS, List.of(
                    linha("  telefone ", "Sim", "Não", "Ativa"),
                    linha("WhatsApp", "", "", ""))));

            assertEquals(List.of("WhatsApp"), p.getNovos().stream().map(PlanilhaVOs.Item::getNome).toList());
            assertEquals("Telefone", p.getAlterados().get(0).getNome());
            assertEquals(new PlanilhaVOs.Mudanca("Padrão do portal", "Não", "Sim"), p.getAlterados().get(0).getMudancas().get(0));
            // a Fax já está inativa: não conta como ausente
            assertEquals(List.of(2L), p.getAusentes().stream().map(PlanilhaVOs.Item::getId).toList());
            verify(cadastroService, never()).salvarOrigem(any());
        }

        @Test
        void soDesativaOAusenteIndicadoENuncaUmIdQualquer() {
            when(cadastroService.listarOrigens(false)).thenReturn(cadastradas);

            PlanilhaVOs.Resultado r = planilha.aplicar(arquivo(PlanilhaOrigens.COLUNAS, List.of(linha("Telefone"))),
                    List.of(2L, 1L, 999L), 7L);

            ArgumentCaptor<OrigemDO> desativada = ArgumentCaptor.forClass(OrigemDO.class);
            verify(origemMapper).updateById(desativada.capture());
            assertEquals(2L, desativada.getValue().getId());
            assertFalse(desativada.getValue().getAtivo());
            assertEquals(1, r.getRemovidos());
            verify(auditoriaService).registrar(eqAcao("itsm.importar_origens"), any(), any(), any());
        }

        @Test
        void linhaRepetidaRecusadaEArquivoVazioRecusadoInteiro() {
            when(cadastroService.listarOrigens(false)).thenReturn(cadastradas);

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(PlanilhaOrigens.COLUNAS,
                    List.of(linha("WhatsApp"), linha("whatsapp"), linha("Telefone", "talvez"))));

            assertEquals(2, p.getRecusados());
            assertTrue(p.getErros().get(0).contains("mais de uma vez"));
            assertTrue(p.getErros().get(1).contains("sim ou não"));
            // quem está numa linha recusada não vira ausente
            assertFalse(p.getAusentes().stream().anyMatch(i -> i.getId() == 1L));

            assertThrows(ServiceException.class, () -> planilha.analisar(arquivo(PlanilhaOrigens.COLUNAS, List.of())));
        }

    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    class Categorias {

        @Mock
        private CadastroService cadastroService;
        @Mock
        private SlaService slaService;
        @Mock
        private CategoriaMapper categoriaMapper;
        @Mock
        private EquipeMapper equipeMapper;
        @Mock
        private AdminUserApi adminUserApi;
        @Mock
        private AuditoriaService auditoriaService;
        @Spy
        private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        @InjectMocks
        private PlanilhaCategorias planilha;

        private final List<CategoriaDO> cadastradas = new ArrayList<>(List.of(
                CategoriaDO.builder().id(10L).parentId(0L).nome("Rede").nomeCompleto("Rede").nivel(1).visivelPortal(true)
                        .paraIncidente(true).paraRequisicao(true).ativo(true).ordem(0).equipeId(5L).slaSolucaoId(20L).build()));

        private void cadastro() {
            when(cadastroService.listarCategorias(false, false)).thenAnswer(i -> new ArrayList<>(cadastradas));
            lenient().when(equipeMapper.selectList()).thenReturn(List.of(EquipeDO.builder().id(5L).nome("Redes").build()));
            SlaVOs.Sla solucao = new SlaVOs.Sla();
            solucao.setId(20L);
            solucao.setNome("Solução 8h");
            solucao.setTipo(SlaService.TIPO_SOLUCAO);
            lenient().when(slaService.listarSlas()).thenReturn(List.of(solucao));
            lenient().when(adminUserApi.getUserMap(anyCollection())).thenReturn(Map.of());
        }

        @Test
        void exportadoEReimportadoNaoMudaNada() {
            cadastro();
            Planilha.Aba aba = planilha.planilha().get(0);

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(aba.colunas(), aba.linhas()));

            assertEquals(1, p.getSemMudanca());
            assertEquals(0, p.getRecusados(), String.join("; ", p.getErros()));
        }

        @Test
        void subcategoriaVemAntesDaSuperiorNovaNoArquivoEMesmoAssimEntra() {
            cadastro();
            // grava "de verdade": a superior nova passa a existir para a filha achar o id
            when(cadastroService.salvarCategoria(any())).thenAnswer(i -> {
                CadastroVOs.CategoriaSalvar r = i.getArgument(0);
                long id = 100L + cadastradas.size();
                CategoriaDO pai = cadastradas.stream().filter(c -> c.getId().equals(r.getParentId())).findFirst().orElse(null);
                cadastradas.add(CategoriaDO.builder().id(id).parentId(r.getParentId()).nome(r.getNome())
                        .nomeCompleto(pai == null ? r.getNome() : pai.getNomeCompleto() + " > " + r.getNome()).ativo(true).build());
                return id;
            });

            planilha.aplicar(arquivo(PlanilhaCategorias.COLUNAS, List.of(
                    linha("Sistemas>E-mail>Sem acesso"),
                    linha("Sistemas > E-mail"),
                    linha("Sistemas"),
                    linha("rede > Wi-Fi", "", "", "", "Redes", "", "Solução 8h"))), null, 7L);

            ArgumentCaptor<CadastroVOs.CategoriaSalvar> salvas = ArgumentCaptor.forClass(CadastroVOs.CategoriaSalvar.class);
            verify(cadastroService, times(4)).salvarCategoria(salvas.capture());
            List<CadastroVOs.CategoriaSalvar> s = salvas.getAllValues();
            assertEquals(List.of("Sistemas", "E-mail", "Wi-Fi", "Sem acesso"), s.stream().map(CadastroVOs.CategoriaSalvar::getNome).toList());
            assertEquals(0L, s.get(0).getParentId());
            assertEquals(cadastradas.get(1).getId(), s.get(1).getParentId());
            assertEquals(10L, s.get(2).getParentId());
            assertEquals(5L, s.get(2).getEquipeId());
            assertEquals(20L, s.get(2).getSlaSolucaoId());
            assertEquals(cadastradas.get(2).getId(), s.get(3).getParentId());
        }

        @Test
        void superiorQueNaoExisteSlaDoTipoErradoELoginDesconhecidoRecusamALinha() {
            cadastro();
            when(adminUserApi.getUserByUsername(anyString())).thenReturn(null);

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(PlanilhaCategorias.COLUNAS, List.of(
                    linha("Telefonia > Ramal"),
                    linha("Rede", "", "", "", "", "Solução 8h"),
                    linha("Rede > Cabo", "", "", "fulano"))));

            assertEquals(3, p.getRecusados());
            assertTrue(p.getErros().stream().anyMatch(e -> e.contains("superior \"Telefonia\"")), String.join("; ", p.getErros()));
            assertTrue(p.getErros().stream().anyMatch(e -> e.contains("é de solução")));
            assertTrue(p.getErros().stream().anyMatch(e -> e.contains("\"fulano\" não encontrado")));
        }

        @Test
        void desativaAAusenteComTodosOsCampos() {
            cadastro();
            CategoriaDO rede = cadastradas.get(0);

            planilha.aplicar(arquivo(PlanilhaCategorias.COLUNAS, List.of(linha("Nova"))), List.of(10L), 7L);

            // update com a entidade inteira: os campos ALWAYS (equipe, SLA) não podem ser zerados
            verify(categoriaMapper).updateById(rede);
            assertFalse(rede.getAtivo());
            assertEquals(5L, rede.getEquipeId());
        }

    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    class Equipes {

        @Mock
        private CadastroService cadastroService;
        @Mock
        private EquipeMapper equipeMapper;
        @Mock
        private AdminUserApi adminUserApi;
        @Mock
        private AuditoriaService auditoriaService;
        @Spy
        private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        @InjectMocks
        private PlanilhaEquipes planilha;

        private static AdminUserRespDTO usuario(long id, String login, int status) {
            AdminUserRespDTO u = new AdminUserRespDTO();
            u.setId(id);
            u.setUsername(login);
            u.setStatus(status);
            return u;
        }

        @Test
        void membrosPeloLoginESupervisorForaDosMembrosEntraTambem() {
            CadastroVOs.EquipeResp redes = new CadastroVOs.EquipeResp();
            redes.setId(5L);
            redes.setNome("Redes");
            redes.setAtivo(true);
            when(cadastroService.listarEquipes(false)).thenReturn(List.of(redes));
            when(adminUserApi.getUserByUsername("ana")).thenReturn(usuario(1, "ana", 0));
            when(adminUserApi.getUserByUsername("bruno")).thenReturn(usuario(2, "bruno", 0));
            when(adminUserApi.getUserByUsername("carla")).thenReturn(usuario(3, "carla", 1));
            when(adminUserApi.getUserMap(anyCollection())).thenReturn(Map.of(1L, usuario(1, "ana", 0), 2L, usuario(2, "bruno", 0)));

            planilha.aplicar(arquivo(PlanilhaEquipes.COLUNAS, List.of(
                    linha("Redes", "", "", "", "ana", "bruno", ""),
                    linha("Suporte", "", "", "", "carla", "", ""))), null, 7L);

            ArgumentCaptor<CadastroVOs.EquipeSalvar> salva = ArgumentCaptor.forClass(CadastroVOs.EquipeSalvar.class);
            // a Suporte foi recusada: a carla está desativada
            verify(cadastroService, times(1)).salvarEquipe(salva.capture());
            List<CadastroVOs.Membro> membros = salva.getValue().getMembros();
            assertEquals(List.of(1L, 2L), membros.stream().map(CadastroVOs.Membro::getUserId).toList());
            assertEquals(List.of(false, true), membros.stream().map(CadastroVOs.Membro::getSupervisor).toList());
        }

    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    class Feriados {

        @Mock
        private SlaService slaService;
        @Mock
        private AuditoriaService auditoriaService;
        @Spy
        private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        @InjectMocks
        private PlanilhaFeriados planilha;

        private final List<FeriadoDO> cadastrados = List.of(
                FeriadoDO.builder().id(1L).nome("Carnaval").dataInicio(LocalDate.of(2026, 2, 16)).dataFim(LocalDate.of(2026, 2, 17))
                        .perpetuo(false).build(),
                FeriadoDO.builder().id(2L).nome("Natal").dataInicio(LocalDate.of(2026, 12, 25)).dataFim(LocalDate.of(2026, 12, 25))
                        .perpetuo(true).build());

        @Test
        void exportadoEReimportadoNaoMudaNada() {
            when(slaService.listarFeriados()).thenReturn(cadastrados);
            Planilha.Aba aba = planilha.planilha().get(0);

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(aba.colunas(), aba.linhas()));

            assertEquals(2, p.getSemMudanca(), String.join("; ", p.getErros()));
        }

        @Test
        void mesmoNomeEmOutroAnoEhOutroFeriadoEDataDigitadaNoExcelEhDiaMes() throws Exception {
            when(slaService.listarFeriados()).thenReturn(cadastrados);
            // data de verdade numa célula com o formato curto do Excel (que sairia 2/9/27 no padrão americano)
            ByteArrayInputStream arquivo;
            try (XSSFWorkbook w = new XSSFWorkbook(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
                Sheet aba = w.createSheet();
                Row t = aba.createRow(0);
                t.createCell(0).setCellValue("Feriado");
                t.createCell(1).setCellValue("Data");
                CellStyle estilo = w.createCellStyle();
                estilo.setDataFormat((short) 14);
                Row r = aba.createRow(1);
                r.createCell(0).setCellValue("Carnaval");
                Cell d = r.createCell(1);
                d.setCellValue(LocalDate.of(2027, 2, 9));
                d.setCellStyle(estilo);
                Row natal = aba.createRow(2);
                natal.createCell(0).setCellValue("Natal");
                natal.createCell(1).setCellValue("25/12/2026");
                w.write(saida);
                arquivo = new ByteArrayInputStream(saida.toByteArray());
            }

            PlanilhaVOs.Previa p = planilha.analisar(arquivo);

            assertEquals(List.of("Carnaval (09/02/2027)"), p.getNovos().stream().map(PlanilhaVOs.Item::getNome).toList(),
                    String.join("; ", p.getErros()));
            assertEquals(1, p.getSemMudanca());
            // o Carnaval de 2026 não está no arquivo: pode sair (feriado não tem situação, então é removido)
            assertEquals(List.of(1L), p.getAusentes().stream().map(PlanilhaVOs.Item::getId).toList());
        }

    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    class Calendarios {

        @Mock
        private SlaService slaService;
        @Mock
        private AuditoriaService auditoriaService;
        @Spy
        private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        @InjectMocks
        private PlanilhaCalendarios planilha;

        private static SlaVOs.Periodo periodo(int dia, String inicio, String fim) {
            SlaVOs.Periodo p = new SlaVOs.Periodo();
            p.setDiaSemana(dia);
            p.setInicio(inicio);
            p.setFim(fim);
            return p;
        }

        private SlaVOs.Calendario comercial() {
            SlaVOs.Calendario c = new SlaVOs.Calendario();
            c.setId(3L);
            c.setNome("Comercial");
            c.setPeriodos(new ArrayList<>(List.of(periodo(1, "08:00", "12:00"), periodo(1, "13:00", "17:00"), periodo(6, "08:00", "12:00"))));
            c.setFeriadoIds(new ArrayList<>(List.of(2L)));
            return c;
        }

        private void cadastro(SlaVOs.Calendario... calendarios) {
            lenient().when(slaService.listarCalendarios()).thenReturn(List.of(calendarios));
            lenient().when(slaService.listarFeriados()).thenReturn(List.of(
                    FeriadoDO.builder().id(1L).nome("Carnaval").dataInicio(LocalDate.of(2026, 2, 16)).build(),
                    FeriadoDO.builder().id(4L).nome("Carnaval").dataInicio(LocalDate.of(2027, 2, 9)).build(),
                    FeriadoDO.builder().id(2L).nome("Natal").dataInicio(LocalDate.of(2026, 12, 25)).build()));
            lenient().when(slaService.listarSlas()).thenReturn(List.of());
        }

        @Test
        void exportadoEReimportadoNaoMudaNada() {
            cadastro(comercial());
            Planilha.Aba aba = planilha.planilha().get(0);
            assertEquals("08:00-12:00, 13:00-17:00", aba.linhas().get(0).get(2));
            assertEquals("Natal (25/12/2026)", aba.linhas().get(0).get(9));

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(aba.colunas(), aba.linhas()));

            assertEquals(1, p.getSemMudanca(), String.join("; ", p.getErros()));
        }

        @Test
        void diaQueNaoVeioMantemEFeriadoPeloNomeSoQuandoEhUnico() {
            cadastro(comercial());

            planilha.aplicar(arquivo(List.of("Calendário", "Segunda", "Feriados"), List.of(
                    linha("Comercial", "8:00 às 12:00; 14:00-18:00", "Natal"))), null, 7L);

            ArgumentCaptor<SlaVOs.Calendario> salvo = ArgumentCaptor.forClass(SlaVOs.Calendario.class);
            verify(slaService).salvarCalendario(salvo.capture());
            List<String> periodos = salvo.getValue().getPeriodos().stream()
                    .map(x -> x.getDiaSemana() + " " + x.getInicio() + "-" + x.getFim()).toList();
            // o sábado não veio no arquivo e ficou como estava
            assertEquals(List.of("1 08:00-12:00", "1 14:00-18:00", "6 08:00-12:00"), periodos);
            assertEquals(List.of(2L), salvo.getValue().getFeriadoIds());

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(List.of("Calendário", "Terça", "Feriados"), List.of(
                    linha("Plantão", "08:00-14:00, 12:00-18:00", ""),
                    linha("Escola", "", "Carnaval"))));
            assertEquals(2, p.getRecusados());
            assertTrue(p.getErros().get(0).contains("se sobrepõem"), p.getErros().get(0));
            assertTrue(p.getErros().get(1).contains("Carnaval (16/02/2026)"), p.getErros().get(1));
        }

        @Test
        void calendarioDeUmSlaNaoEhOferecidoParaSair() {
            cadastro(comercial());
            SlaVOs.Sla sla = new SlaVOs.Sla();
            sla.setCalendarioId(3L);
            when(slaService.listarSlas()).thenReturn(List.of(sla));

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(PlanilhaCalendarios.COLUNAS, List.of(linha("Outro"))));

            assertTrue(p.getAusentes().isEmpty());
        }

    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    class Slas {

        @Mock
        private SlaService slaService;
        @Mock
        private EquipeMapper equipeMapper;
        @Mock
        private AdminUserApi adminUserApi;
        @Mock
        private AuditoriaService auditoriaService;
        @Spy
        private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        @InjectMocks
        private PlanilhaSlas planilha;

        private SlaVOs.Sla oitoHoras() {
            SlaVOs.Sla s = new SlaVOs.Sla();
            s.setId(20L);
            s.setNome("Solução 8h");
            s.setTipo(SlaService.TIPO_SOLUCAO);
            s.setTempo(8);
            s.setUnidade("hora");
            s.setCalendarioId(3L);
            s.setFimExpediente(false);
            s.setAtivo(true);
            SlaVOs.Nivel n = new SlaVOs.Nivel();
            n.setId(9L);
            n.setNome("Avisar antes");
            n.setMinutos(-30L);
            s.setNiveis(new ArrayList<>(List.of(n)));
            return s;
        }

        private void cadastro(SlaVOs.Sla... slas) {
            lenient().when(slaService.listarSlas()).thenReturn(List.of(slas));
            SlaVOs.Calendario c = new SlaVOs.Calendario();
            c.setId(3L);
            c.setNome("Comercial");
            lenient().when(slaService.listarCalendarios()).thenReturn(List.of(c));
            lenient().when(slaService.listarPorPrioridade()).thenReturn(List.of());
            lenient().when(adminUserApi.getUserMap(anyCollection())).thenReturn(Map.of());
        }

        @Test
        void exportadoEReimportadoNaoMudaNada() {
            cadastro(oitoHoras());
            List<Planilha.Aba> abas = planilha.planilha();
            assertEquals(3, abas.size());
            assertEquals(1, abas.get(1).linhas().size());

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(abas.get(0).colunas(), abas.get(0).linhas()));

            assertEquals(1, p.getSemMudanca(), String.join("; ", p.getErros()));
        }

        @Test
        void alteraOPrazoMantendoONivelETrocarOTipoERecusado() {
            cadastro(oitoHoras());

            planilha.aplicar(arquivo(PlanilhaSlas.COLUNAS, List.of(
                    linha("Solução 8h", "Solução", "6", "horas", "24 horas, 7 dias"),
                    linha("Atendimento 1h", "Atendimento", "1", "hora"),
                    linha("Solução 8h ", "Atendimento"))), null, 7L);

            ArgumentCaptor<SlaVOs.Sla> salvos = ArgumentCaptor.forClass(SlaVOs.Sla.class);
            // a terceira linha repete o nome: é recusada e não grava
            verify(slaService, times(2)).salvarSla(salvos.capture());
            SlaVOs.Sla alterado = salvos.getAllValues().get(0);
            assertEquals(6, alterado.getTempo());
            assertNull(alterado.getCalendarioId());
            assertEquals(List.of(9L), alterado.getNiveis().stream().map(SlaVOs.Nivel::getId).toList());
            assertEquals(SlaService.TIPO_ATENDIMENTO, salvos.getAllValues().get(1).getTipo());
            assertTrue(salvos.getAllValues().get(1).getNiveis().isEmpty());

            PlanilhaVOs.Previa p = planilha.analisar(arquivo(PlanilhaSlas.COLUNAS, List.of(linha("Solução 8h", "Atendimento"))));
            assertTrue(p.getErros().get(0).contains("não muda pela planilha"), p.getErros().get(0));
        }

    }

    private static String eqAcao(String acao) {
        return org.mockito.ArgumentMatchers.eq(acao);
    }

}
