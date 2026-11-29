package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EquipeMembroDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoAtorMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMembroMapper;
import cn.iocoder.yudao.module.itsm.dominio.Distribuicao;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DistribuicaoServiceTest {

    private static final long EQUIPE = 7L;

    @Mock
    private EquipeMapper equipeMapper;
    @Mock
    private EquipeMembroMapper equipeMembroMapper;
    @Mock
    private ChamadoAtorMapper atorMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private PermissionApi permissionApi;
    @InjectMocks
    private DistribuicaoService service;

    // ---------------------------------------------------------------- regra pura

    @Test
    void rodizioSegueDoProximoDepoisDoUltimoEVoltaAoComeco() {
        List<Long> t = List.of(30L, 10L, 20L);
        assertEquals(10L, Distribuicao.escolher(Distribuicao.RODIZIO, t, null, Map.of()));
        assertEquals(20L, Distribuicao.escolher(Distribuicao.RODIZIO, t, 10L, Map.of()));
        assertEquals(10L, Distribuicao.escolher(Distribuicao.RODIZIO, t, 30L, Map.of()));
        // quem recebeu por último saiu da equipe: segue do próximo id
        assertEquals(30L, Distribuicao.escolher(Distribuicao.RODIZIO, t, 25L, Map.of()));
        assertNull(Distribuicao.escolher(Distribuicao.NENHUMA, t, null, Map.of()));
        assertNull(Distribuicao.escolher(Distribuicao.RODIZIO, List.of(), null, Map.of()));
    }

    @Test
    void menosOcupadoEEmpateDesempatadoPeloRodizio() {
        List<Long> t = List.of(10L, 20L, 30L);
        assertEquals(20L, Distribuicao.escolher(Distribuicao.MENOS_OCUPADO, t, null, Map.of(10L, 3L, 20L, 1L, 30L, 2L)));
        // 10 e 30 sem nenhum aberto: o último foi o 10, então vai o 30
        assertEquals(30L, Distribuicao.escolher(Distribuicao.MENOS_OCUPADO, t, 10L, Map.of(20L, 4L)));
    }

    // ---------------------------------------------------------------- serviço

    private static AdminUserRespDTO usuario(long id, int status) {
        AdminUserRespDTO u = new AdminUserRespDTO();
        u.setId(id);
        u.setNickname("Técnico " + id);
        u.setStatus(status);
        return u;
    }

    private static EquipeMembroDO membro(long userId, boolean supervisor) {
        return EquipeMembroDO.builder().equipeId(EQUIPE).userId(userId).supervisor(supervisor).build();
    }

    private void equipe(String modo, Long ultimo, EquipeMembroDO... membros) {
        when(equipeMapper.travar(EQUIPE)).thenReturn(EquipeDO.builder().id(EQUIPE).nome("Redes").ativo(true)
                .distribuicao(modo).ultimoDistribuidoId(ultimo).build());
        lenient().when(equipeMembroMapper.selectList(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq(EQUIPE))).thenReturn(List.of(membros));
    }

    @Test
    void pulaDesativadoQuemNaoAtendeESupervisorEMarcaAVez() {
        equipe(Distribuicao.RODIZIO, null, membro(10, false), membro(20, false), membro(30, true), membro(40, false));
        Map<Long, AdminUserRespDTO> us = new HashMap<>(Map.of(10L, usuario(10, 1), 20L, usuario(20, 0),
                30L, usuario(30, 0), 40L, usuario(40, 0)));
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(us);
        when(permissionApi.hasAnyPermissions(anyLong(), eq(ChamadoService.P_ATENDER))).thenAnswer(i -> !i.getArgument(0).equals(40L));

        DistribuicaoService.Escolha e = service.escolher(EQUIPE);

        // 10 desativado, 40 não atende, 30 é supervisor e há outro membro: sobra o 20
        assertEquals(20L, e.userId());
        assertEquals("Técnico 20 (equipe Redes, rodízio)", e.descricao());
        verify(equipeMapper).marcarDistribuido(EQUIPE, 20L);
    }

    @Test
    void supervisorRecebeQuandoEOUnicoQueAtende() {
        equipe(Distribuicao.MENOS_OCUPADO, null, membro(30, true));
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Map.of(30L, usuario(30, 0)));
        when(permissionApi.hasAnyPermissions(anyLong(), anyString())).thenReturn(true);
        when(atorMapper.abertosPorTecnico(anyCollection(), anyInt(), anyInt())).thenReturn(List.of());

        assertEquals(30L, service.escolher(EQUIPE).userId());
    }

    @Test
    void equipeQueNaoDistribuiNaoMexeEmNada() {
        when(equipeMapper.travar(EQUIPE)).thenReturn(EquipeDO.builder().id(EQUIPE).ativo(true).distribuicao(Distribuicao.NENHUMA).build());

        assertNull(service.escolher(EQUIPE));
        verify(equipeMapper, never()).marcarDistribuido(anyLong(), anyLong());
        verifyNoInteractions(equipeMembroMapper);
    }

}
