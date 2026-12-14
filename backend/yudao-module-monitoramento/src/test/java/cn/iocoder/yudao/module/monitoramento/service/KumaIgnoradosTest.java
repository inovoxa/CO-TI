package cn.iocoder.yudao.module.monitoramento.service;

import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.monitoramento.controller.admin.vo.KumaVOs;
import cn.iocoder.yudao.module.monitoramento.controller.admin.vo.MonitorVOs;
import cn.iocoder.yudao.module.monitoramento.dal.dataobject.KumaServidorDO;
import cn.iocoder.yudao.module.monitoramento.dal.dataobject.MonitorDO;
import cn.iocoder.yudao.module.monitoramento.dal.mysql.MonKumaServidorMapper;
import cn.iocoder.yudao.module.monitoramento.dal.mysql.MonMonitorMapper;
import cn.iocoder.yudao.module.monitoramento.service.verificador.ClienteKuma;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.invocation.Invocation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Sincronizar com o Kuma: o que a pessoa ignora deixa de vir como novo, e só volta quando ela pede. */
class KumaIgnoradosTest {

    private static final long SERVIDOR = 9L, PESSOA = 1L;

    private KumaServidorService service;
    private MonKumaServidorMapper servidores;
    private MonMonitorMapper monitores;
    private ClienteKuma clienteKuma;
    private MonitorService monitorService;
    private JdbcTemplate jdbc;
    /** o que está guardado em monitor.kuma_ignorado */
    private final Set<String> ignorados = new LinkedHashSet<>();

    private final List<ClienteKuma.MonitorKuma> noKuma = List.of(
            kuma("1", "Link · UPA Vila Xavier"), kuma("2", "Rede teste 192.168.99.0"), kuma("3", "Portal da Prefeitura"));

    @BeforeAll
    static void mybatis() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), MonitorDO.class);
    }

    @BeforeEach
    void cenario() {
        servidores = mock(MonKumaServidorMapper.class);
        monitores = mock(MonMonitorMapper.class);
        clienteKuma = mock(ClienteKuma.class);
        monitorService = mock(MonitorService.class);
        // update devolve 1 (uma linha) e a consulta devolve os ignorados guardados
        jdbc = mock(JdbcTemplate.class, inv -> switch (inv.getMethod().getName()) {
            case "update" -> 1;
            case "queryForList" -> new ArrayList<>(ignorados);
            default -> RETURNS_DEFAULTS.answer(inv);
        });
        service = new KumaServidorService();
        ReflectionTestUtils.setField(service, "monKumaServidorMapper", servidores);
        ReflectionTestUtils.setField(service, "monMonitorMapper", monitores);
        ReflectionTestUtils.setField(service, "clienteKuma", clienteKuma);
        ReflectionTestUtils.setField(service, "monitorService", monitorService);
        ReflectionTestUtils.setField(service, "auditoriaService", mock(AuditoriaService.class));
        ReflectionTestUtils.setField(service, "jdbcTemplate", jdbc);

        KumaServidorDO s = KumaServidorDO.builder().id(SERVIDOR).nome("Kuma").url("http://kuma").build();
        when(servidores.selectById(SERVIDOR)).thenReturn(s);
        when(clienteKuma.monitores(any(), eq(true))).thenReturn(noKuma);
        // o "Link · UPA Vila Xavier" (id 1 no Kuma) já é acompanhado
        MonitorDO acompanhado = MonitorDO.builder().id(100L).nome("Link · UPA Vila Xavier").tipo("kuma").kumaServidorId(SERVIDOR)
                .consulta("1").alvo("10.20.1.1").build();
        when(monitores.selectList(any(Wrapper.class))).thenReturn(List.of(acompanhado));
    }

    @Test
    void ignoradoNaoApareceComoNovo() {
        ignorados.add("2");

        Map<String, String> situacao = service.previa(SERVIDOR).getItens().stream()
                .collect(Collectors.toMap(KumaVOs.ItemAoVivo::getChave, KumaVOs.ItemAoVivo::getSituacao));

        assertEquals(Map.of("1", "igual", "2", "ignorado", "3", "novo"), situacao);
    }

    @Test
    void ignorarGuardaSoOQueNaoEAcompanhado() {
        KumaVOs.SincronizarReq req = pedido();
        req.setIgnorar(List.of("2", "1", "inexistente"));

        KumaVOs.SincronizarResultado r = service.sincronizar(req, PESSOA);

        assertEquals(1, r.getIgnorados(), "o já acompanhado (1) e o que não está no Kuma ficam de fora");
        List<Object[]> inseridos = chamadas("INSERT INTO monitor.kuma_ignorado");
        assertEquals(1, inseridos.size());
        assertArrayEquals(new Object[]{SERVIDOR, "2", "Rede teste 192.168.99.0", PESSOA}, inseridos.get(0));
        verify(monitorService).aplicarImportacao(eq(List.of()), eq(List.of())); // nenhum monitor criado, mudado ou excluído
    }

    @Test
    void voltarAMostrarTiraDaLista() {
        KumaVOs.SincronizarReq req = pedido();
        req.setVoltar(List.of("2"));

        assertEquals(1, service.sincronizar(req, PESSOA).getVoltaram());
        assertArrayEquals(new Object[]{SERVIDOR, "2"}, chamadas("DELETE FROM monitor.kuma_ignorado").get(0));
    }

    @Test
    void trazerUmIgnoradoTiraDaListaDeIgnorados() {
        ignorados.add("3");
        KumaVOs.SincronizarReq req = pedido();
        req.setAdicionar(List.of("3"));

        assertEquals(1, service.sincronizar(req, PESSOA).getAdicionados());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MonitorVOs.Monitor>> gravar = ArgumentCaptor.forClass(List.class);
        verify(monitorService).aplicarImportacao(gravar.capture(), any());
        assertEquals("3", gravar.getValue().get(0).getConsulta());
        assertArrayEquals(new Object[]{SERVIDOR, "3"}, chamadas("DELETE FROM monitor.kuma_ignorado").get(0));
    }

    // ------------------------------------------------------------------ apoio

    private static KumaVOs.SincronizarReq pedido() {
        KumaVOs.SincronizarReq req = new KumaVOs.SincronizarReq();
        req.setServidorId(SERVIDOR);
        return req;
    }

    /** Os argumentos de cada jdbc.update cujo SQL começa com {@code inicio} */
    private List<Object[]> chamadas(String inicio) {
        List<Object[]> l = new ArrayList<>();
        for (Invocation i : mockingDetails(jdbc).getInvocations()) {
            Object[] a = i.getRawArguments();
            if ("update".equals(i.getMethod().getName()) && a[0] instanceof String sql && sql.strip().startsWith(inicio)) {
                l.add((Object[]) a[1]);
            }
        }
        return l;
    }

    private static ClienteKuma.MonitorKuma kuma(String id, String nome) {
        return new ClienteKuma.MonitorKuma(id, nome, "ping", null, "10.20." + id + ".1", null, 1, null, null);
    }

}
