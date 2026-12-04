package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** O portal fala com a pessoa sem termos técnicos e só do que ela pode ajudar a resolver. */
class AvisosMeuComputadorTest {

    @Test
    void semProblemaNaoHaAviso() {
        AtivoDO a = AtivoDO.builder().origem("ocs").antivirus("ok").soSemSuporte(false).discoTotalMb(500_000L).discoLivreMb(200_000L).build();
        assertTrue(SegurancaService.avisos(a, Map.of()).isEmpty());
    }

    @Test
    void suspeitoDiscoCheioESistemaSemSuporte() {
        AtivoDO a = AtivoDO.builder().origem("ocs").antivirus("ok").soSemSuporte(true).discoTotalMb(100_000L).discoLivreMb(5_000L).build();
        var l = SegurancaService.avisos(a, Map.of("suspeito", List.of("AnyDesk", "AnyDesk")));
        assertEquals(3, l.size());
        assertEquals("perigo", l.get(0).get("nivel"));
        assertTrue(l.get(0).get("texto").contains("(AnyDesk)"), "sem repetir o nome");
        assertTrue(l.stream().anyMatch(x -> x.get("texto").contains("4 GB livres")));
    }

    @Test
    void antivirusSoComAgente() {
        AtivoDO manual = AtivoDO.builder().origem("manual").antivirus("ausente").build();
        assertTrue(SegurancaService.avisos(manual, Map.of()).isEmpty());
        AtivoDO agente = AtivoDO.builder().origem("ocs").antivirus("desatualizado").build();
        assertTrue(SegurancaService.avisos(agente, Map.of()).get(0).get("texto").contains("desatualizado"));
    }

}
