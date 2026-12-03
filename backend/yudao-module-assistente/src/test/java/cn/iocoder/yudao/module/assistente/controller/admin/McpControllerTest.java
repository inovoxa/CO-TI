package cn.iocoder.yudao.module.assistente.controller.admin;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Formato JSON-RPC das respostas do MCP. */
class McpControllerTest {

    @Test
    void respostaEErroNoFormatoJsonRpc() {
        Map<String, Object> r = McpController.resultado(7, Map.of("tools", java.util.List.of()));
        assertEquals("2.0", r.get("jsonrpc"));
        assertEquals(7, r.get("id"));
        assertTrue(r.containsKey("result"));
        Map<String, Object> e = McpController.erro("a", -32601, "método não suportado: x");
        assertEquals("a", e.get("id"));
        assertEquals(-32601, ((Map<?, ?>) e.get("error")).get("code"));
        assertFalse(e.containsKey("result"));
    }

    @Test
    void versaoDoProtocoloConhecida() {
        assertTrue(McpController.VERSOES.contains(McpController.VERSAO_PROTOCOLO));
    }
}
