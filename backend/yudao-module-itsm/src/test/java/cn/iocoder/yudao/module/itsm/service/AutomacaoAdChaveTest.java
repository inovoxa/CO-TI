package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.module.itsm.ad.ExecutorAdSimulado;
import cn.iocoder.yudao.module.itsm.dal.dataobject.ExecucaoAdDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.ExecucaoAdMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Chave da automação no formulário e pausa geral */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AutomacaoAdChaveTest {

    @InjectMocks
    private ExecucaoAdService service;
    @Mock
    private ExecucaoAdMapper execucaoMapper;

    private ExecucaoAdDO criada(boolean aprovacao, boolean ligada) {
        service.criar(1L, "Reset", Map.of(), aprovacao, ligada);
        ArgumentCaptor<ExecucaoAdDO> c = ArgumentCaptor.forClass(ExecucaoAdDO.class);
        verify(execucaoMapper).insert(c.capture());
        return c.getValue();
    }

    @Test
    void desligadaSemAprovacaoEsperaConfirmar() {
        ExecucaoAdDO e = criada(false, false);
        assertEquals("aguardando_confirmacao", e.getStatus());
    }

    @Test
    void ligadaSemAprovacaoVaiParaAFila() {
        assertEquals("pronta", criada(false, true).getStatus());
    }

    @Test
    void desligadaComAprovacaoAprovadaAindaEsperaConfirmar() {
        ExecucaoAdDO e = criada(true, false);
        assertEquals("aguardando_aprovacao", e.getStatus());
        e.setId(7L);
        when(execucaoMapper.selectByChamadoId(1L)).thenReturn(e);
        service.liberar(1L);
        ArgumentCaptor<ExecucaoAdDO> c = ArgumentCaptor.forClass(ExecucaoAdDO.class);
        verify(execucaoMapper).updateById(c.capture());
        assertEquals("aguardando_confirmacao", c.getValue().getStatus());
    }

    @Test
    void ligadaComAprovacaoAprovadaVaiParaAFila() {
        ExecucaoAdDO e = criada(true, true);
        e.setId(7L);
        when(execucaoMapper.selectByChamadoId(1L)).thenReturn(e);
        service.liberar(1L);
        ArgumentCaptor<ExecucaoAdDO> c = ArgumentCaptor.forClass(ExecucaoAdDO.class);
        verify(execucaoMapper).updateById(c.capture());
        assertEquals("pronta", c.getValue().getStatus());
    }

    @Test
    void pausadaNadaRoda() {
        ReflectionTestUtils.setField(service, "executor", new ExecutorAdSimulado());
        when(execucaoMapper.pausada()).thenReturn(true);
        assertEquals(0, service.processarFila());
        verify(execucaoMapper, never()).selectIdsProntas(anyInt());
        verify(execucaoMapper, never()).marcarInterrompidas(anyInt());
    }

}
