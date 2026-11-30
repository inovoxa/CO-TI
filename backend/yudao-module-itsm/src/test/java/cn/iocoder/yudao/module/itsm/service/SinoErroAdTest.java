package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.infra.api.websocket.WebSocketSenderApi;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoAtorDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoAtorMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.ChamadoMapper;
import cn.iocoder.yudao.module.itsm.dal.mysql.EquipeMembroMapper;
import cn.iocoder.yudao.module.itsm.enums.AtorTipo;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.UserRoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.UserRoleMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.notify.NotifySendService;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Aviso no sino quando a automação no AD falha */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SinoErroAdTest {

    @InjectMocks
    private SinoChamadoService sino;
    @Mock
    private ChamadoMapper chamadoMapper;
    @Mock
    private ChamadoAtorMapper chamadoAtorMapper;
    @Mock
    private EquipeMembroMapper equipeMembroMapper;
    @Mock
    private AdminUserMapper adminUserMapper;
    @Mock
    private RoleMapper roleMapper;
    @Mock
    private UserRoleMapper userRoleMapper;
    @Mock
    private NotifySendService notifySendService;
    @Mock
    private WebSocketSenderApi webSocketSenderApi;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void chamadoComUmTecnico() {
        when(chamadoMapper.selectById(10L)).thenReturn(ChamadoDO.builder().id(10L).titulo("Reset de senha").build());
        when(chamadoAtorMapper.selectList(any(SFunction.class), eq(10L))).thenReturn(List.of(
                ChamadoAtorDO.builder().chamadoId(10L).tipo(AtorTipo.TECNICO.getCodigo()).userId(1L).build(),
                ChamadoAtorDO.builder().chamadoId(10L).tipo(AtorTipo.SOLICITANTE.getCodigo()).userId(9L).notificar(true).build()));
        when(adminUserMapper.selectByIds(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(id -> {
                    AdminUserDO u = new AdminUserDO();
                    u.setId(id);
                    u.setStatus(id == 3L ? CommonStatusEnum.DISABLE.getStatus() : CommonStatusEnum.ENABLE.getStatus());
                    return u;
                }).toList());
    }

    private void perfil(String codigo, long roleId, Long... usuarios) {
        RoleDO r = new RoleDO();
        r.setId(roleId);
        r.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(roleMapper.selectByCode(codigo)).thenReturn(r);
        when(userRoleMapper.selectListByRoleIds(List.of(roleId))).thenReturn(Arrays.stream(usuarios).map(u -> {
            UserRoleDO ur = new UserRoleDO();
            ur.setUserId(u);
            ur.setRoleId(roleId);
            return ur;
        }).toList());
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Map<String, Object>> avisados() {
        ArgumentCaptor<Long> quem = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(notifySendService, atLeast(0)).sendSingleNotifyToAdmin(quem.capture(), eq("coti_execucao_ad_erro"), params.capture());
        Map<Long, Map<String, Object>> m = new LinkedHashMap<>();
        for (int i = 0; i < quem.getAllValues().size(); i++) {
            m.put(quem.getAllValues().get(i), params.getAllValues().get(i));
        }
        return m;
    }

    @Test
    void tecnicoDoChamadoECoordenadoresAtivosSemOSolicitante() {
        perfil(SinoChamadoService.PERFIL_COORDENADOR, 50013L, 2L, 3L);
        sino.avisarErroAd(10L, "Reset");
        Map<Long, Map<String, Object>> a = avisados();
        assertEquals(Set.of(1L, 2L), a.keySet(), "solicitante e coordenador desativado ficam de fora");
        assertEquals("/servicedesk/execucoes-ad?chamado=10", a.get(2L).get("link"));
        assertEquals("Reset", a.get(2L).get("acao"));
        verify(roleMapper, never()).selectByCode(SinoChamadoService.PERFIL_ADMIN);
    }

    @Test
    void semCoordenadorAvisaOAdministrador() {
        perfil(SinoChamadoService.PERFIL_COORDENADOR, 50013L);
        perfil(SinoChamadoService.PERFIL_ADMIN, 1L, 4L);
        sino.avisarErroAd(10L, "Criar");
        assertEquals(Set.of(1L, 4L), avisados().keySet());
    }

    @Test
    void falhaNoAvisoNaoSobe() {
        when(chamadoMapper.selectById(10L)).thenThrow(new IllegalStateException("banco fora"));
        assertDoesNotThrow(() -> sino.avisarErroAd(10L, "Reset"));
    }

}
