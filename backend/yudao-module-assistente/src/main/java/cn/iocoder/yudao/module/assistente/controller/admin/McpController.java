package cn.iocoder.yudao.module.assistente.controller.admin;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.assistente.service.FerramentasInternas;
import cn.iocoder.yudao.module.assistente.service.IntegridadeService;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.infraestrutura.service.IntegracaoApiService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.function.Function;

/**
 * Servidor MCP (Model Context Protocol, transporte HTTP "streamable", respostas JSON) do CO-TI, só de leitura: as
 * consultas do Assistente para um cliente como o Claude Code ou o Claude Desktop. A autenticação é uma chave de API
 * com o escopo mcp:consultar (Infraestrutura → Integrações); cada chamada roda como a pessoa da chave, então valem as
 * permissões e o escopo de unidade dela, como nas telas. Ferramentas que alteram dados não aparecem. Cada consulta
 * fica na auditoria.
 *
 * <p>Também atende GET /saude: o checkup do CO-TI em JSON, para um monitor externo (Uptime Kuma, Zabbix).
 */
@Slf4j
@Tag(name = "CO-TI - MCP (só leitura)")
@RestController
@RequestMapping("/integracao/v1")
public class McpController {

    static final String VERSAO_PROTOCOLO = "2025-06-18";
    static final Set<String> VERSOES = Set.of("2025-06-18", "2025-03-26", "2024-11-05");

    @Resource
    private IntegracaoApiService api;
    @Resource
    private FerramentasInternas ferramentas;
    @Resource
    private IntegridadeService integridadeService;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private AuditoriaService auditoria;

    @PostMapping("/mcp")
    @Operation(summary = "MCP: initialize, tools/list e tools/call (só leitura)")
    @PermitAll
    public ResponseEntity<Object> mcp(@RequestHeader(value = "Authorization", required = false) String autorizacao,
                                      @RequestBody Map<String, Object> pedido, HttpServletRequest request) {
        return comPessoa(autorizacao, request, userId -> {
            Object id = pedido.get("id");
            String metodo = Objects.toString(pedido.get("method"), "");
            if (id == null) {
                return ResponseEntity.accepted().build();   // notificação (ex.: notifications/initialized): sem resposta
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> params = pedido.get("params") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
            return switch (metodo) {
                case "initialize" -> ResponseEntity.ok(resultado(id, inicializar(params)));
                case "ping" -> ResponseEntity.ok(resultado(id, Map.of()));
                case "tools/list" -> ResponseEntity.ok(resultado(id, Map.of("tools", ferramentas.definicoesSoLeitura(userId))));
                case "tools/call" -> ResponseEntity.ok(resultado(id, chamar(params, userId)));
                default -> ResponseEntity.ok(erro(id, -32601, "método não suportado: " + metodo));
            };
        });
    }

    @GetMapping("/mcp")
    @PermitAll
    public ResponseEntity<Object> semStream() {
        // sem notificações do servidor: o cliente usa só POST
        return ResponseEntity.status(405).body(Map.of("erro", "use POST"));
    }

    @GetMapping("/saude")
    @Operation(summary = "Checkup do CO-TI (backup, espaço, rotinas, filas, banco, inventário) para um monitor externo")
    @PermitAll
    public ResponseEntity<Object> saude(@RequestHeader(value = "Authorization", required = false) String autorizacao,
                                        HttpServletRequest request) {
        return comPessoa(autorizacao, request, userId -> {
            IntegridadeService.Resultado r = integridadeService.verificar(userId);
            // monitor externo olha o código: 200 = ok ou atenção, 503 = problema
            return ResponseEntity.status("problema".equals(r.situacao()) ? 503 : 200).body(r);
        });
    }

    // ======================================================================================= protocolo

    private Map<String, Object> inicializar(Map<String, Object> params) {
        String pedida = Objects.toString(params.get("protocolVersion"), VERSAO_PROTOCOLO);
        return Map.of(
                "protocolVersion", VERSOES.contains(pedida) ? pedida : VERSAO_PROTOCOLO,
                "capabilities", Map.of("tools", Map.of("listChanged", false)),
                "serverInfo", Map.of("name", "co-ti", "version", "1.4"),
                "instructions", "Consultas do CO-TI (Service Desk, inventário, monitoramento, logs) só de leitura, com as permissões"
                        + " da pessoa dona da chave. Para um checkup geral, comece por integridade_coti.");
    }

    private Map<String, Object> chamar(Map<String, Object> params, Long userId) {
        String nome = Objects.toString(params.get("name"), "");
        @SuppressWarnings("unchecked")
        Map<String, Object> args = params.get("arguments") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        String json = ferramentas.executarSoLeitura(nome, args, userId);
        auditoria.registrar("integracao.mcp", userId, null, Map.of("ferramenta", nome, "argumentos", JsonUtils.toJsonString(args)));
        boolean falhou = json.startsWith("{\"erro\"");
        return Map.of("content", List.of(Map.of("type", "text", "text", json)), "isError", falhou);
    }

    static Map<String, Object> resultado(Object id, Object r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jsonrpc", "2.0");
        m.put("id", id);
        m.put("result", r);
        return m;
    }

    static Map<String, Object> erro(Object id, int codigo, String mensagem) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jsonrpc", "2.0");
        m.put("id", id);
        m.put("error", Map.of("code", codigo, "message", mensagem));
        return m;
    }

    // ======================================================================================= identidade

    /**
     * Autentica a chave e roda {@code f} como a pessoa dela: sem isto a requisição não teria usuário logado e o escopo de
     * unidade não filtraria nada. O contexto é limpo no fim, aconteça o que acontecer.
     */
    private ResponseEntity<Object> comPessoa(String autorizacao, HttpServletRequest request, Function<Long, ResponseEntity<Object>> f) {
        IntegracaoApiService.ChaveAtiva chave;
        try {
            chave = api.autenticar(autorizacao, ServletUtils.getClientIP(), IntegracaoApiService.MCP);
        } catch (IntegracaoApiService.ApiException e) {
            return switch (e.falha) {
                case NAO_AUTORIZADO -> ResponseEntity.status(401).body(Map.of("erro", "não autorizado"));
                case SEM_ESCOPO -> ResponseEntity.status(403).body(Map.of("erro", "esta chave não tem o escopo mcp:consultar"));
                case LIMITE -> ResponseEntity.status(429).body(Map.of("erro", "limite de pedidos por minuto atingido"));
            };
        }
        AdminUserRespDTO pessoa = adminUserApi.getUser(chave.solicitanteId());
        if (pessoa == null || !CommonStatusEnum.isEnable(pessoa.getStatus())) {
            return ResponseEntity.status(403).body(Map.of("erro", "a pessoa ligada a esta chave está desativada"));
        }
        try {
            SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(pessoa.getId()).setUserType(UserTypeEnum.ADMIN.getValue())
                    .setTenantId(1L), request);
            return f.apply(pessoa.getId());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

}
