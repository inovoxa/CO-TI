package cn.iocoder.yudao.module.itsm.service;

import cn.iocoder.yudao.module.itsm.controller.admin.vo.CatalogoVOs;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** O que a tela Execuções no AD mostra de cada operação */
class ExecucaoAdTelaTest {

    private static Map<String, Object> mapa(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    @Test
    void contaAfetadaEOLoginDoFormularioNaoODeQuemPediu() {
        Map<String, Object> reset = mapa("login_solicitante", "chefe.rh", "login_usuario_reset", "patricia.paiva");
        assertEquals("patricia.paiva", ExecucaoAdService.conta(reset, Map.of()));
        // numa criação concluída, vale o login que o script criou
        assertEquals("joao.silva2", ExecucaoAdService.conta(mapa("nome_completo", "João Silva"), Map.of("login", "joao.silva2")));
        // criação ainda não feita: não há conta
        assertNull(ExecucaoAdService.conta(mapa("nome_completo", "João Silva", "login_solicitante", "chefe"), Map.of()));
    }

    @Test
    void camposComRotuloSemONumeroDoChamadoESemVazios() {
        List<CatalogoVOs.Campo> c = ExecucaoAdService.campos(mapa("nome_completo", "Patrícia", "chamado_id", "149979",
                "celular", "", "qual_sistema", "Windows"));
        assertEquals(List.of(new CatalogoVOs.Campo("Nome completo", "Patrícia"), new CatalogoVOs.Campo("Qual sistema", "Windows")), c);
    }

}
