package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.TermoVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EstoqueItemDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.EstoqueTipoDO;
import cn.iocoder.yudao.module.itsm.dal.dataobject.TermoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.EstoqueMappers;
import cn.iocoder.yudao.module.itsm.dal.mysql.TermoMapper;
import cn.iocoder.yudao.module.itsm.dominio.Termo;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Só a própria pessoa assina, uma vez, e exatamente o texto que leu. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TermoServiceTest {

    @InjectMocks
    private TermoService service;
    @Mock
    private TermoMapper termoMapper;
    @Mock
    private EstoqueMappers.Item itemMapper;
    @Mock
    private EstoqueMappers.Tipo tipoMapper;
    @Mock
    private AdminUserMapper adminUserMapper;
    @Mock
    private AuditoriaService auditoriaService;

    private TermoDO termo;

    @BeforeAll
    static void tabelas() {
        MapperBuilderAssistant m = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> c : List.of(TermoDO.class, EstoqueItemDO.class, EstoqueTipoDO.class)) {
            if (TableInfoHelper.getTableInfo(c) == null) {
                TableInfoHelper.initTableInfo(m, c);
            }
        }
    }

    @BeforeEach
    void preparar() {
        String doc = Termo.documento(new Termo.Dados(7, "Maria Silva", "maria", null, null, "Celular", "Samsung A15", "3567", null, null,
                null, LocalDateTime.of(2026, 12, 3, 10, 0), null));
        termo = TermoDO.builder().id(7L).itemId(3L).userId(50L).pessoa("Maria Silva").documento(doc).hash(Termo.hash(doc))
                .situacao(Termo.PENDENTE).build();
        when(termoMapper.selectByIdParaAtualizar(7L)).thenReturn(termo);
        when(termoMapper.selectById(7L)).thenReturn(termo);
        when(itemMapper.selectByIds(anyCollection())).thenReturn(List.of());
        when(tipoMapper.selectList()).thenReturn(List.of());
        when(adminUserMapper.selectByIds(anyCollection())).thenReturn(List.of());
    }

    private static TermoVOs.AssinarReq pedido(String hash) {
        TermoVOs.AssinarReq r = new TermoVOs.AssinarReq();
        r.setId(7L);
        r.setHash(hash);
        return r;
    }

    @Test
    void aPessoaAssinaOProprioTermo() {
        service.assinar(pedido(termo.getHash()), 50L, "10.0.0.9", "Firefox");
        verify(termoMapper).update(isNull(), any());
        verify(auditoriaService).registrar(eq("itsm.termo_assinado"), eq(50L), isNull(), anyMap());
    }

    @Test
    void outraPessoaNaoAssina() {
        assertThrows(ServiceException.class, () -> service.assinar(pedido(termo.getHash()), 51L, "10.0.0.9", "Firefox"));
        verify(termoMapper, never()).update(any(), any());
    }

    @Test
    void naoAssinaDuasVezes() {
        termo.setSituacao(Termo.ASSINADO);
        ServiceException e = assertThrows(ServiceException.class, () -> service.assinar(pedido(termo.getHash()), 50L, null, null));
        assertTrue(e.getMessage().contains("já foi assinado"));
    }

    @Test
    void codigoDiferenteDoQueFoiLidoNaoAssina() {
        assertThrows(ServiceException.class, () -> service.assinar(pedido("0".repeat(64)), 50L, null, null));
        verify(termoMapper, never()).update(any(), any());
    }

    @Test
    void documentoAlteradoNoBancoNaoAssina() {
        String hash = termo.getHash();
        termo.setDocumento(termo.getDocumento().replace("Samsung", "Motorola"));
        ServiceException e = assertThrows(ServiceException.class, () -> service.assinar(pedido(hash), 50L, null, null));
        assertTrue(e.getMessage().contains("alterado"));
    }

    @Test
    void soOPendentePodeSerCancelado() {
        termo.setSituacao(Termo.ASSINADO);
        TermoVOs.CancelarReq r = new TermoVOs.CancelarReq();
        r.setId(7L);
        r.setMotivo("entregue errado");
        assertThrows(ServiceException.class, () -> service.cancelar(r, 1L));
    }

}
