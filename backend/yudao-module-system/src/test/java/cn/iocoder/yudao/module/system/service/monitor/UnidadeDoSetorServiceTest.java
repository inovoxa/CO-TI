package cn.iocoder.yudao.module.system.service.monitor;

import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.monitor.MonitorUnitDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.dal.mysql.monitor.MonitorUnitMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class UnidadeDoSetorServiceTest {

    @InjectMocks
    private UnidadeDoSetorService service;
    @Mock
    private MonitorUnitMapper unitMapper;
    @Mock
    private DeptMapper deptMapper;

    // Prefeitura (1) → Saúde (10) → UBS Centro (100, é unidade) → Farmácia (1000)
    //               → Administração (20, não é unidade)
    @BeforeEach
    void arvore() {
        lenient().when(deptMapper.selectList()).thenReturn(List.of(dept(1L, 0L), dept(10L, 1L), dept(100L, 10L),
                dept(1000L, 100L), dept(20L, 1L)));
        lenient().when(unitMapper.selectList()).thenReturn(List.of(unidade(100L, "UBS Centro", 0)));
    }

    @Test
    void subsetorUsaAUnidadeAcima() {
        assertEquals(Map.of(100L, "UBS Centro", 1000L, "UBS Centro"), service.nomeDaUnidade(List.of(100L, 1000L)));
    }

    @Test
    void setorForaDeUnidadeFicaSem() {
        assertEquals(Map.of(), service.nomeDaUnidade(List.of(10L, 20L, 1L)));
    }

    @Test
    void duasUnidadesNoSetorFicaAAtiva() {
        lenient().when(unitMapper.selectList()).thenReturn(List.of(unidade(100L, "A desativada", 1),
                unidade(100L, "UBS Centro", 0)));
        assertEquals(Map.of(100L, "UBS Centro"), service.unidades());
    }

    private static DeptDO dept(Long id, Long pai) {
        DeptDO d = new DeptDO();
        d.setId(id);
        d.setParentId(pai);
        return d;
    }

    private static MonitorUnitDO unidade(Long dept, String nome, int status) {
        MonitorUnitDO u = new MonitorUnitDO();
        u.setDeptId(dept);
        u.setName(nome);
        u.setStatus(status);
        return u;
    }

}
