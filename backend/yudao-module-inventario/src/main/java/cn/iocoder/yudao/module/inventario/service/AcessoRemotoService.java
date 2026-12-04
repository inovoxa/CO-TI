package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.HistoricoAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbHistoricoMapper;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.ACESSO_REMOTO_INVALIDO;

/**
 * Acesso remoto a partir do inventário: o botão da ficha monta um link para o programa de acesso remoto instalado no
 * computador do técnico (ex.: aspia://...) com o IP da máquina, a partir de um modelo configurável com {ip} e {nome}.
 * O CO-TI não conecta nada sozinho: só abre o programa, e registra quem pediu o acesso a qual máquina.
 */
@Service
public class AcessoRemotoService {

    static final String CHAVE = "coti.acesso-remoto.modelo";
    /** Esquemas que um link aberto pelo navegador nunca pode ter: rodariam código na página ou leriam arquivos locais */
    static final Set<String> PROIBIDOS = Set.of("javascript", "data", "vbscript", "file", "blob", "about");
    private static final Pattern ESQUEMA = Pattern.compile("^([a-zA-Z][a-zA-Z0-9+.-]{1,30}):.+");
    /** IPv4, IPv6 ou nome de máquina: só o que pode ir num link sem mudar o sentido dele */
    private static final Pattern ENDERECO = Pattern.compile("^[0-9a-zA-Z.:\\-\\[\\]]{1,100}$");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbHistoricoMapper cmdbHistoricoMapper;
    @Resource
    private AuditoriaService auditoria;

    public String modelo() {
        List<String> l = jdbcTemplate.queryForList("SELECT value FROM infra_config WHERE config_key = ? AND deleted = 0", String.class, CHAVE);
        return l.isEmpty() || l.get(0) == null ? "" : l.get(0).trim();
    }

    public void salvarModelo(String modelo, Long userId) {
        String m = modelo == null ? "" : modelo.trim();
        if (!m.isEmpty()) {
            String erro = erroDoModelo(m);
            if (erro != null) {
                throw exception(ACESSO_REMOTO_INVALIDO, erro);
            }
        }
        if (jdbcTemplate.update("UPDATE infra_config SET value = ?, update_time = now() WHERE config_key = ? AND deleted = 0", m, CHAVE) == 0) {
            jdbcTemplate.update("""
                    INSERT INTO infra_config (id, category, type, name, config_key, value, visible, remark, creator, updater, deleted)
                    VALUES (nextval('infra_config_seq'), 'coti', 1, 'Modelo do link de acesso remoto', ?, ?, true,
                            'Inventário: ficha do ativo → Acesso remoto', '1', '1', 0)
                    """, CHAVE, m);
        }
        auditoria.registrar("inventario.acesso_remoto_modelo", userId, null, Map.of("modelo", m));
    }

    /** O que está errado no modelo, ou nulo. */
    static String erroDoModelo(String m) {
        var r = ESQUEMA.matcher(m);
        if (!r.matches()) {
            return "o modelo precisa começar pelo programa, como aspia://";
        }
        String esquema = r.group(1).toLowerCase(Locale.ROOT);
        if (PROIBIDOS.contains(esquema) || esquema.equals("http") || esquema.equals("https")) {
            return "use o link do programa de acesso remoto (ex.: aspia://), não " + esquema + ":";
        }
        if (!m.contains("{ip}")) {
            return "o modelo precisa ter {ip} no lugar do endereço da máquina";
        }
        return null;
    }

    /**
     * O link para esta máquina; fica na auditoria e no histórico do ativo. O escopo de unidade vale (mapper). Sem modelo
     * configurado devolve vazio: a tela copia o IP para o técnico colar no programa (o Aspia não tem link).
     */
    public String link(Long ativoId, Long userId) {
        String m = modelo();
        AtivoDO a = cmdbAtivoMapper.selectById(ativoId);
        if (a == null) {
            throw exception(ACESSO_REMOTO_INVALIDO, "máquina não encontrada");
        }
        String ip = a.getIp() == null ? "" : a.getIp().trim();
        if (!ENDERECO.matcher(ip).matches()) {
            throw exception(ACESSO_REMOTO_INVALIDO, "a máquina não tem IP no inventário");
        }
        String link = m.isEmpty() ? "" : montar(m, ip, a.getNome());
        auditoria.registrar("inventario.acesso_remoto", userId, null, Map.of("ativo", a.getNome(), "ip", ip));
        cmdbHistoricoMapper.insert(HistoricoAtivoDO.builder().ativoId(a.getId()).quando(LocalDateTime.now()).tipo("manual")
                .campo("acesso_remoto").depois((m.isEmpty() ? "IP copiado para acesso remoto (" : "Acesso remoto pedido (") + ip + ")")
                .userId(userId).build());
        return link;
    }

    static String montar(String modelo, String ip, String nome) {
        return modelo.replace("{ip}", ip)
                .replace("{nome}", URLEncoder.encode(nome == null ? "" : nome, StandardCharsets.UTF_8).replace("+", "%20"));
    }

}
