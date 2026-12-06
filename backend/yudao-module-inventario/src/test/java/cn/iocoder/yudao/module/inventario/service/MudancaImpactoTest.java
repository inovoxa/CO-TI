package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImpactoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.MudancaImpactoVOs;
import cn.iocoder.yudao.module.itsm.enums.MudancaStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MudancaImpactoTest {

    private static final LocalDateTime INICIO = LocalDateTime.of(2026, 12, 12, 8, 0);
    private static final LocalDateTime FIM = INICIO.plusHours(2);

    @Test
    void janelaValeComAMudancaAbertaEDentroDoHorario() {
        int aceita = MudancaStatus.ACEITA.getCodigo();
        assertTrue(MudancaImpactoService.emJanela(aceita, INICIO, FIM, INICIO));
        assertTrue(MudancaImpactoService.emJanela(aceita, INICIO, FIM, INICIO.plusMinutes(30)));
        assertTrue(MudancaImpactoService.emJanela(aceita, INICIO, FIM, FIM));
        assertFalse(MudancaImpactoService.emJanela(aceita, INICIO, FIM, INICIO.minusMinutes(1)));
        assertFalse(MudancaImpactoService.emJanela(aceita, INICIO, FIM, FIM.plusMinutes(1)));
    }

    @Test
    void aplicadaOuEncerradaNaoSegura() {
        for (MudancaStatus s : List.of(MudancaStatus.APLICADA, MudancaStatus.FECHADA, MudancaStatus.CANCELADA, MudancaStatus.RECUSADA)) {
            assertFalse(MudancaImpactoService.emJanela(s.getCodigo(), INICIO, FIM, INICIO.plusMinutes(10)), s.name());
            assertNotNull(MudancaImpactoService.semManutencao(s.getCodigo(), INICIO, FIM, INICIO));
        }
    }

    @Test
    void semJanelaDizOQueFalta() {
        int nova = MudancaStatus.NOVA.getCodigo();
        assertTrue(MudancaImpactoService.semManutencao(nova, null, FIM, INICIO).contains("início"));
        assertTrue(MudancaImpactoService.semManutencao(nova, FIM, INICIO, INICIO).contains("antes do início"));
        assertTrue(MudancaImpactoService.semManutencao(nova, INICIO, FIM, FIM.plusDays(1)).contains("terminou"));
        assertNull(MudancaImpactoService.semManutencao(nova, INICIO, FIM, INICIO.minusDays(1)));
        assertFalse(MudancaImpactoService.emJanela(nova, null, null, INICIO));
    }

    @Test
    void somaSemRepetirNemContarOsEscolhidos() {
        // a mudança mexe no switch do andar (2) e num PC dele (10); o PC também aparece como afetado do switch
        MudancaImpactoVOs.Equipamento sw = equipamento(2L), pc = equipamento(10L);
        ImpactoVOs.Impacto doSwitch = impacto(afetado(10L, 1, 100L), afetado(11L, 1, 100L), afetado(12L, 1, null));
        doSwitch.getSistemas().add(sistema(7L));
        ImpactoVOs.Impacto doPc = impacto();
        doPc.getSistemas().add(sistema(7L));
        doPc.getSistemas().add(sistema(8L));

        MudancaImpactoVOs.Resumo r = MudancaImpactoService.combinar(List.of(sw, pc), List.of(doSwitch, doPc));

        assertEquals(List.of(11L, 12L), r.getAfetados().stream().map(ImpactoVOs.Afetado::getAtivoId).toList());
        assertEquals(1, r.getPessoas().size());
        assertEquals(1, r.getPessoas().get(0).getEquipamentos());
        assertEquals(List.of(7L, 8L), r.getSistemas().stream().map(ImpactoVOs.Sistema::getMonitorId).toList());
        assertEquals(2, r.getPorTipo().get("desktop"));
        assertFalse(r.getSemDados());
    }

    @Test
    void semEquipamentosNaoDizQueFaltamDados() {
        MudancaImpactoVOs.Resumo r = MudancaImpactoService.combinar(List.of(), List.of());
        assertFalse(r.getSemDados());
        assertTrue(r.getAfetados().isEmpty());
    }

    private static MudancaImpactoVOs.Equipamento equipamento(Long id) {
        MudancaImpactoVOs.Equipamento e = new MudancaImpactoVOs.Equipamento();
        e.setAtivoId(id);
        return e;
    }

    private static ImpactoVOs.Impacto impacto(ImpactoVOs.Afetado... afetados) {
        ImpactoVOs.Impacto i = new ImpactoVOs.Impacto();
        i.getAfetados().addAll(List.of(afetados));
        i.setSemDados(false);
        return i;
    }

    private static ImpactoVOs.Afetado afetado(Long id, int nivel, Long usuarioId) {
        ImpactoVOs.Afetado f = new ImpactoVOs.Afetado();
        f.setAtivoId(id);
        f.setNome("PC-" + id);
        f.setTipo("desktop");
        f.setNivel(nivel);
        f.setUsuarioId(usuarioId);
        f.setUsuario(usuarioId == null ? null : "Ana");
        return f;
    }

    private static ImpactoVOs.Sistema sistema(Long id) {
        ImpactoVOs.Sistema s = new ImpactoVOs.Sistema();
        s.setMonitorId(id);
        return s;
    }

}
