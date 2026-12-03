package cn.iocoder.yudao.module.identidade.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.identidade.service.HigieneAdService.*;
import static org.junit.jupiter.api.Assertions.*;

/** Classificação das contas na higiene do AD. */
class HigieneAdTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 3, 9, 0);

    private static HigieneAdService.Conta conta(boolean ativa, LocalDateTime ultimoLogin, LocalDateTime senha, LocalDateTime criada) {
        HigieneAdService.Conta c = new HigieneAdService.Conta();
        c.setLogin("x");
        c.setAtiva(ativa);
        c.setUltimoLogin(ultimoLogin);
        c.setSenhaTrocadaEm(senha);
        c.setCriadaEm(criada);
        return c;
    }

    private static List<String> achados(HigieneAdService.Conta c) {
        return HigieneAdService.achados(c, AGORA, 90, 180);
    }

    @Test
    void contaEmDiaNaoTemAchado() {
        assertTrue(achados(conta(true, AGORA.minusDays(3), AGORA.minusDays(20), AGORA.minusYears(2))).isEmpty());
    }

    @Test
    void contaDesativadaNoAdNaoEntra() {
        HigieneAdService.Conta c = conta(false, AGORA.minusYears(3), AGORA.minusYears(3), AGORA.minusYears(5));
        c.setStatusNoCoti(1);
        c.setPrivilegiada(true);
        assertTrue(achados(c).isEmpty());
    }

    @Test
    void semUsoPeloUltimoLoginOuNuncaUsada() {
        assertTrue(achados(conta(true, AGORA.minusDays(120), AGORA.minusDays(20), AGORA.minusYears(1))).contains(SEM_USO));
        // nunca entrou: conta antiga é sem uso, conta recém-criada ainda não
        assertTrue(achados(conta(true, null, null, AGORA.minusDays(60))).contains(SEM_USO));
        assertFalse(achados(conta(true, null, null, AGORA.minusDays(5))).contains(SEM_USO));
    }

    @Test
    void desativadaNoCotiComContaAtivaNoAd() {
        HigieneAdService.Conta c = conta(true, AGORA.minusDays(1), AGORA.minusDays(10), AGORA.minusYears(1));
        c.setStatusNoCoti(1);
        assertEquals(List.of(DESATIVADO_NO_COTI), achados(c));
        c.setStatusNoCoti(0);
        assertTrue(achados(c).isEmpty());
    }

    @Test
    void senhaNuncaExpiraNaoContaComoAntiga() {
        HigieneAdService.Conta c = conta(true, AGORA.minusDays(1), AGORA.minusYears(4), AGORA.minusYears(5));
        assertEquals(List.of(SENHA_ANTIGA), achados(c));
        c.setSenhaNuncaExpira(true);
        assertEquals(List.of(SENHA_NUNCA_EXPIRA), achados(c));
    }

    @Test
    void privilegiadaSemUsoSaiComOsDois() {
        HigieneAdService.Conta c = conta(true, AGORA.minusDays(200), AGORA.minusDays(10), AGORA.minusYears(3));
        c.setPrivilegiada(true);
        assertTrue(achados(c).containsAll(List.of(SEM_USO, PRIVILEGIADA)));
    }
}
