package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.seguranca.CifradorSegredos;
import cn.iocoder.yudao.module.inventario.config.InventarioProperties;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SnmpVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.RedeDispositivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.SnmpAlvoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.SnmpCredencialDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbLeituraPaginasMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbRedeDispositivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbSnmpAlvoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbSnmpCredencialMapper;
import cn.iocoder.yudao.module.inventario.dominio.Normalizacao;
import cn.iocoder.yudao.module.inventario.dominio.OidTelefone;
import cn.iocoder.yudao.module.inventario.dominio.Faixas;
import cn.iocoder.yudao.module.inventario.dominio.PortasSwitch;
import cn.iocoder.yudao.module.inventario.dominio.SnmpLeitura;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.*;

/**
 * Inventário por SNMP do que não tem agente: impressoras, switches, roteadores, nobreaks. Os alvos são os IPs que a
 * descoberta de rede achou (menos as máquinas com agente) e os ativos cadastrados com IP. As credenciais são tentadas
 * em ordem; a que respondeu fica lembrada para o IP.
 */
@Service
@Slf4j
public class SnmpService {

    public static final String CONTEXTO = "inventario-snmp";
    static final int PARALELO = 16;

    @Resource
    private InventarioProperties inventarioProperties;
    @Resource
    private CmdbSnmpCredencialMapper cmdbSnmpCredencialMapper;
    @Resource
    private CmdbSnmpAlvoMapper cmdbSnmpAlvoMapper;
    @Resource
    private CmdbLeituraPaginasMapper cmdbLeituraPaginasMapper;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbRedeDispositivoMapper cmdbRedeDispositivoMapper;
    @Resource
    private InventarioAgenteService inventarioAgenteService;
    @Resource
    private CifradorSegredos cifradorSegredos;
    @Resource
    private SwitchPortaService switchPortaService;
    @Resource
    private ImpactoService impactoService;
    @Resource
    private TelefoneOidService telefoneOidService;
    /** Switches que outro módulo conhece (monitores SNMP do Uptime Kuma) */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private List<AlvosSnmpExternos> fontesExternas = List.of();
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** Cada faixa extra vai até /22 (1.022 IPs) e todas juntas até isto, para a varredura não virar uma varredura da cidade */
    static final int MAXIMO_IPS_FAIXAS = 4096;
    static final int MENOR_PREFIXO = 22;
    /** Linhas por tabela do switch (a de MACs de um switch central passa de mil) */
    static final int MAXIMO_LINHAS_SWITCH = 8192;

    private volatile boolean varrendo;

    // ======================================================================================= credenciais

    public List<SnmpVOs.Credencial> credenciais() {
        return cmdbSnmpCredencialMapper.selectList(new LambdaQueryWrapperX<SnmpCredencialDO>()
                .orderByAsc(SnmpCredencialDO::getOrdem).orderByAsc(SnmpCredencialDO::getId)).stream().map(c -> {
            SnmpVOs.Credencial vo = new SnmpVOs.Credencial();
            vo.setId(c.getId());
            vo.setNome(c.getNome());
            vo.setVersao(c.getVersao());
            vo.setUsuario(c.getUsuario());
            vo.setNivel(c.getNivel());
            vo.setAuthProtocolo(c.getAuthProtocolo());
            vo.setPrivProtocolo(c.getPrivProtocolo());
            vo.setPorta(c.getPorta());
            vo.setOrdem(c.getOrdem());
            vo.setAtivo(c.getAtivo());
            // segredos nunca voltam: só se estão definidos
            vo.setComunidadeDefinida(c.getComunidadeCifrada() != null);
            vo.setAuthSenhaDefinida(c.getAuthSenhaCifrada() != null);
            vo.setPrivSenhaDefinida(c.getPrivSenhaCifrada() != null);
            return vo;
        }).toList();
    }

    public Long salvarCredencial(SnmpVOs.Credencial req) {
        if (!cifradorSegredos.configurado()) {
            throw exception(SNMP_SEM_CHAVE_MESTRA);
        }
        SnmpCredencialDO atual = req.getId() == null ? null : cmdbSnmpCredencialMapper.selectById(req.getId());
        if (req.getId() != null && atual == null) {
            throw exception(SNMP_CREDENCIAL_NAO_EXISTE);
        }
        SnmpCredencialDO c = SnmpCredencialDO.builder().id(req.getId()).nome(req.getNome().strip()).versao(req.getVersao())
                .porta(req.getPorta() == null ? 161 : req.getPorta()).ordem(req.getOrdem() == null ? 0 : req.getOrdem())
                .ativo(!Boolean.FALSE.equals(req.getAtivo())).build();
        if ("v2c".equals(req.getVersao())) {
            String comunidade = vazio(req.getComunidade());
            if (comunidade == null && (atual == null || atual.getComunidadeCifrada() == null)) {
                throw exception(SNMP_CREDENCIAL_INCOMPLETA, "informe a comunidade");
            }
            if (comunidade != null) {
                c.setComunidadeCifrada(cifradorSegredos.cifrar(comunidade, CONTEXTO));
            }
        } else if ("v3".equals(req.getVersao())) {
            if (vazio(req.getUsuario()) == null) {
                throw exception(SNMP_CREDENCIAL_INCOMPLETA, "informe o usuário v3");
            }
            String nivel = Optional.ofNullable(req.getNivel()).orElse("authPriv");
            if (!Set.of("noAuthNoPriv", "authNoPriv", "authPriv").contains(nivel)) {
                throw exception(SNMP_CREDENCIAL_INCOMPLETA, "nível de segurança inválido");
            }
            c.setUsuario(req.getUsuario().strip());
            c.setNivel(nivel);
            c.setAuthProtocolo(Optional.ofNullable(req.getAuthProtocolo()).orElse("SHA"));
            c.setPrivProtocolo(Optional.ofNullable(req.getPrivProtocolo()).orElse("AES"));
            if (!"noAuthNoPriv".equals(nivel)) {
                c.setAuthSenhaCifrada(senha(req.getAuthSenha(), atual == null ? null : atual.getAuthSenhaCifrada(), "senha de autenticação"));
            }
            if ("authPriv".equals(nivel)) {
                c.setPrivSenhaCifrada(senha(req.getPrivSenha(), atual == null ? null : atual.getPrivSenhaCifrada(), "senha de privacidade"));
            }
        } else {
            throw exception(SNMP_CREDENCIAL_INCOMPLETA, "versão deve ser v2c ou v3");
        }
        if (c.getId() == null) {
            cmdbSnmpCredencialMapper.insert(c);
        } else {
            cmdbSnmpCredencialMapper.updateById(c);
        }
        return c.getId();
    }

    /** v3: senha nova (mínimo 8, exigência do USM) ou a que já estava guardada. */
    private String senha(String nova, String guardada, String rotulo) {
        String s = vazio(nova);
        if (s == null) {
            if (guardada == null) {
                throw exception(SNMP_CREDENCIAL_INCOMPLETA, "informe a " + rotulo);
            }
            return guardada;
        }
        if (s.length() < 8) {
            throw exception(SNMP_CREDENCIAL_INCOMPLETA, "a " + rotulo + " precisa de pelo menos 8 caracteres");
        }
        return cifradorSegredos.cifrar(s, CONTEXTO);
    }

    public void excluirCredencial(Long id) {
        cmdbSnmpCredencialMapper.deleteById(id);
    }

    /**
     * Sem nenhuma credencial cadastrada, a varredura usa a comunidade padrão da rede (v2c "public"), para os switches do
     * Kuma e da descoberta serem lidos sem passo extra. Cadastrar uma credencial na tela substitui esta.
     */
    static final SnmpCredencialDO PADRAO = SnmpCredencialDO.builder().nome("public v2c (padrão)").versao("v2c").porta(161).ordem(0)
            .ativo(true).build();
    /** Switch antigo que só fala SNMP v1 */
    static final SnmpCredencialDO PADRAO_V1 = SnmpCredencialDO.builder().nome("public v1 (padrão)").versao("v1").porta(161).ordem(1)
            .ativo(true).build();

    private SnmpCliente.Credencial decifrar(SnmpCredencialDO c) {
        if (c == PADRAO || c == PADRAO_V1) {
            return new SnmpCliente.Credencial(c.getVersao(), "public", null, null, null, null, null, null, 161);
        }
        return new SnmpCliente.Credencial(c.getVersao(),
                c.getComunidadeCifrada() == null ? null : cifradorSegredos.decifrar(c.getComunidadeCifrada(), CONTEXTO),
                c.getUsuario(), c.getNivel(), c.getAuthProtocolo(),
                c.getAuthSenhaCifrada() == null ? null : cifradorSegredos.decifrar(c.getAuthSenhaCifrada(), CONTEXTO),
                c.getPrivProtocolo(), c.getPrivSenhaCifrada() == null ? null : cifradorSegredos.decifrar(c.getPrivSenhaCifrada(), CONTEXTO),
                c.getPorta() == null ? 161 : c.getPorta());
    }

    // ======================================================================================= varredura

    /** Consulta um IP agora (botão "Testar" da tela). Grava o ativo se responder. */
    @DataPermission(enable = false)
    public SnmpVOs.Resultado consultar(String ip) {
        if (!RedeService.ipValido(ip)) {
            throw exception(SNMP_IP_INVALIDO);
        }
        List<SnmpCredencialDO> creds = ativas();
        boolean doKuma = externos(false).stream().anyMatch(e -> ip.equals(e.ip()));
        try (SnmpCliente cliente = new SnmpCliente(inventarioProperties.getSnmpTempoLimiteMs(), 1)) {
            SnmpVOs.Resultado r = consultar(cliente, ip, creds, true, doKuma);
            if (r.getAtivoId() != null && ("rede".equals(r.getTipo()) || doKuma)) {
                recalcularImpacto();
            }
            return r;
        } catch (java.io.IOException e) {
            throw exception(SNMP_FALHA, e.getMessage());
        }
    }

    /** Varre todos os alvos. Uma varredura por vez; devolve o resumo. */
    @DataPermission(enable = false)
    public SnmpVOs.Varredura varrer() {
        if (varrendo) {
            throw exception(SNMP_VARRENDO);
        }
        varrendo = true;
        SnmpVOs.Varredura res = new SnmpVOs.Varredura();
        long ini = System.currentTimeMillis();
        try {
            List<SnmpCredencialDO> creds = ativas();
            Set<String> alvos = alvos();
            Set<String> deFora = new HashSet<>();
            for (AlvosSnmpExternos.Alvo e : externos(true)) {
                deFora.add(e.ip());
                if (alvos.add(e.ip())) {
                    res.setExternos(res.getExternos() + 1);
                }
            }
            Set<String> soDaFaixa = new TreeSet<>(ipsDasFaixas(faixasGuardadas()));
            soDaFaixa.removeAll(alvos);
            alvos.addAll(soDaFaixa);
            res.setAlvos(alvos.size());
            if (creds.isEmpty() || alvos.isEmpty()) {
                return res;
            }
            ExecutorService pool = Executors.newFixedThreadPool(PARALELO);
            try (SnmpCliente cliente = new SnmpCliente(inventarioProperties.getSnmpTempoLimiteMs(), 1)) {
                List<Future<SnmpVOs.Resultado>> fs = new ArrayList<>();
                for (String ip : alvos) {
                    boolean registrarSemResposta = !soDaFaixa.contains(ip);
                    boolean doKuma = deFora.contains(ip);
                    fs.add(pool.submit(() -> consultar(cliente, ip, creds, registrarSemResposta, doKuma)));
                }
                for (Future<SnmpVOs.Resultado> f : fs) {
                    try {
                        SnmpVOs.Resultado r = f.get(5, TimeUnit.MINUTES);
                        if (r.isRespondeu()) {
                            res.setResponderam(res.getResponderam() + 1);
                            if (r.getAtivoId() != null) {
                                res.setGravados(res.getGravados() + 1);
                            }
                        }
                    } catch (ExecutionException | TimeoutException e) {
                        log.warn("[snmp] falha numa consulta: {}", e.getMessage());
                    }
                }
            } finally {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException e) {
            throw exception(SNMP_FALHA, e.getMessage());
        } finally {
            varrendo = false;
            res.setDuracaoMs(System.currentTimeMillis() - ini);
        }
        log.info("[snmp] varredura: {} alvos, {} responderam, {} gravados em {} ms", res.getAlvos(), res.getResponderam(), res.getGravados(),
                res.getDuracaoMs());
        if (res.getGravados() > 0) {
            recalcularImpacto();
        }
        return res;
    }

    private List<SnmpCredencialDO> ativas() {
        List<SnmpCredencialDO> l = cmdbSnmpCredencialMapper.selectList(new LambdaQueryWrapperX<SnmpCredencialDO>()
                .eq(SnmpCredencialDO::getAtivo, true).orderByAsc(SnmpCredencialDO::getOrdem).orderByAsc(SnmpCredencialDO::getId));
        return l.isEmpty() ? List.of(PADRAO, PADRAO_V1) : l;
    }

    /**
     * IPs a consultar: o que a descoberta achou (sem as máquinas com agente e sem os ignorados) e os ativos manuais ou
     * SNMP com IP.
     */
    Set<String> alvos() {
        Set<Long> comAgente = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().in(AtivoDO::getOrigem, "ocs", "glpi_agent"))
                .stream().map(AtivoDO::getId).collect(Collectors.toSet());
        Set<String> l = new TreeSet<>();
        for (RedeDispositivoDO d : cmdbRedeDispositivoMapper.selectList(new LambdaQueryWrapperX<RedeDispositivoDO>()
                .eq(RedeDispositivoDO::getIgnorado, false))) {
            if (d.getAtivoId() == null || !comAgente.contains(d.getAtivoId())) {
                l.add(d.getIp());
            }
        }
        for (AtivoDO a : cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().in(AtivoDO::getOrigem, "manual", "snmp")
                .ne(AtivoDO::getSituacao, "baixado").isNotNull(AtivoDO::getIp))) {
            if (RedeService.ipValido(a.getIp())) {
                l.add(a.getIp());
            }
        }
        return l;
    }

    /**
     * Alvos das outras fontes (Kuma), só com IP válido. Uma fonte que falha fica de fora desta vez.
     *
     * @param agora true = lê a fonte (varredura); false = a última leitura guardada (telas)
     */
    public List<AlvosSnmpExternos.Alvo> externos(boolean agora) {
        List<AlvosSnmpExternos.Alvo> l = new ArrayList<>();
        for (AlvosSnmpExternos f : fontesExternas) {
            try {
                (agora ? f.alvos() : f.guardados()).stream().filter(a -> RedeService.ipValido(a.ip())).forEach(l::add);
            } catch (RuntimeException e) {
                log.warn("[snmp] alvos de {} ficaram de fora: {}", f.getClass().getSimpleName(), e.getMessage());
            }
        }
        return l;
    }

    /** @param registrarSemResposta false = IP só da faixa extra: sem resposta, não entra na lista de consultados */
    /**
     * @param doKuma veio de um monitor SNMP do Kuma: é switch para quem o monitora, então as portas são lidas mesmo que a
     *               descrição não diga (switch que se apresenta só como "Linux", de fabricante que o CTI não conhece)
     */
    private SnmpVOs.Resultado consultar(SnmpCliente cliente, String ip, List<SnmpCredencialDO> creds, boolean registrarSemResposta,
                                        boolean doKuma) {
        SnmpVOs.Resultado res = new SnmpVOs.Resultado();
        res.setIp(ip);
        SnmpAlvoDO alvo = cmdbSnmpAlvoMapper.selectOne(SnmpAlvoDO::getIp, ip);
        // a credencial que respondeu da última vez primeiro
        List<SnmpCredencialDO> ordem = new ArrayList<>(creds);
        if (alvo != null && alvo.getCredencialId() != null) {
            ordem.sort(Comparator.comparing(c -> !Objects.equals(c.getId(), alvo.getCredencialId())));
        }
        LocalDateTime agora = LocalDateTime.now();
        SnmpLeitura.Dados dados = null;
        SnmpCredencialDO usada = null;
        String erro = null;
        for (SnmpCredencialDO c : ordem) {
            try {
                dados = cliente.ler(ip, decifrar(c));
            } catch (Exception e) {
                erro = e.getClass().getSimpleName() + ": " + e.getMessage();
            }
            if (dados != null) {
                usada = c;
                break;
            }
        }
        Long ativoId = null;
        if (dados != null) {
            res.setRespondeu(true);
            res.setCredencial(usada.getNome());
            SnmpLeitura.Resultado r = SnmpLeitura.interpretar(ip, dados);
            res.setNome(r.resumo().nome());
            res.setTipo(r.resumo().tipo());
            res.setFabricante(r.resumo().fabricante());
            res.setModelo(r.resumo().modelo());
            res.setNumeroSerie(r.resumo().numeroSerie());
            res.setDescricao(r.descricao());
            res.setPaginas(r.paginas());
            res.setSuprimentos(r.suprimentos().stream().map(s -> s.descricao() + (s.percentual() == null ? "" : ": " + s.percentual() + "%")).toList());
            res.setInterfaces(r.interfaces().size());
            try {
                ativoId = gravar(ip, r);
                res.setAtivoId(ativoId);
            } catch (RuntimeException e) {
                log.warn("[snmp] {} respondeu mas não foi gravado: {}", ip, e.getMessage());
                erro = "não gravado: " + e.getMessage();
            }
            if (ativoId != null && ("rede".equals(r.resumo().tipo()) || doKuma)) {
                portas(cliente, ip, decifrar(usada), dados, ativoId);
            }
            if (ativoId != null) {
                // telefone: número, série e gateway que o próprio aparelho informa
                telefoneOidService.aplicar(cliente, ip, decifrar(usada), ativoId, r, dados);
            }
        } else {
            // em SNMP, comunidade errada, versão errada e bloqueio de rede dão o mesmo silêncio: diz o que foi tentado
            String tentadas = ordem.stream().map(c -> c.getNome() + (c.getPorta() == null || c.getPorta() == 161 ? "" : " porta " + c.getPorta()))
                    .collect(Collectors.joining(", "));
            erro = "sem resposta em " + inventarioProperties.getSnmpTempoLimiteMs() + " ms com " + tentadas
                    + (erro == null ? "" : " (" + erro + ")");
        }
        if (dados == null && !registrarSemResposta && alvo == null) {
            res.setErro(erro);
            return res;
        }
        SnmpAlvoDO m = SnmpAlvoDO.builder().ip(ip).ultimaTentativa(agora).erro(dados == null || erro != null ? cortar(erro, 255) : null).build();
        if (dados != null) {
            m.setCredencialId(usada.getId());
            m.setUltimaResposta(agora);
            m.setAtivoId(ativoId);
        }
        if (alvo == null) {
            try {
                cmdbSnmpAlvoMapper.insert(m);
            } catch (org.springframework.dao.DuplicateKeyException ignorado) {
                // outra thread gravou o mesmo IP
            }
        } else {
            m.setId(alvo.getId());
            cmdbSnmpAlvoMapper.updateById(m);
            if (dados != null && erro == null) {
                cmdbSnmpAlvoMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SnmpAlvoDO>()
                        .set(SnmpAlvoDO::getErro, null).eq(SnmpAlvoDO::getId, alvo.getId()));
            }
        }
        res.setErro(dados == null ? erro : null);
        return res;
    }

    /** Switch, roteador ou AP: lê a tabela de MACs e os vizinhos LLDP de cada porta. Falhar aqui não atrapalha o resto. */
    private void portas(SnmpCliente cliente, String ip, SnmpCliente.Credencial c, SnmpLeitura.Dados dados, Long ativoId) {
        try {
            Map<String, Map<String, String>> t = cliente.tabelas(ip, c, PortasSwitch.TABELAS, MAXIMO_LINHAS_SWITCH);
            PortasSwitch.Resultado p = PortasSwitch.interpretar(t, dados.tabela(SnmpLeitura.IF_DESCR));
            switchPortaService.gravar(ativoId, p);
            log.info("[snmp] {}: {} MACs e {} vizinhos LLDP nas portas", ip, p.macs().size(), p.vizinhos().size());
        } catch (Exception e) {
            log.warn("[snmp] {}: não foi possível ler as portas: {}", ip, e.getMessage());
        }
    }

    /** Mapa de impacto: refaz as ligações com as portas recém-lidas. Falhar aqui não atrapalha a varredura. */
    private void recalcularImpacto() {
        try {
            impactoService.recalcular();
        } catch (RuntimeException e) {
            log.warn("[snmp] não foi possível recalcular o mapa de impacto: {}", e.getMessage());
        }
    }

    // ======================================================================================= faixas extras

    /** As faixas guardadas (uma por linha), para a tela */
    public SnmpVOs.FaixasExtras faixas() {
        SnmpVOs.FaixasExtras r = new SnmpVOs.FaixasExtras();
        List<Map<String, Object>> l = jdbcTemplate.queryForList("SELECT c.faixas, c.alterado_em, u.nickname FROM cmdb.snmp_config c"
                + " LEFT JOIN system_users u ON u.id = c.alterado_por WHERE c.id = 1");
        if (!l.isEmpty()) {
            r.setFaixas((String) l.get(0).get("faixas"));
            Object em = l.get(0).get("alterado_em");
            r.setAlteradoEm(em == null ? null : ((java.sql.Timestamp) em).toLocalDateTime());
            r.setAlteradoPor((String) l.get(0).get("nickname"));
        }
        r.setIps(ipsDasFaixas(r.getFaixas()).size());
        return r;
    }

    /** Guarda as faixas normalizadas; recusa faixa inválida, maior que /22 ou o total acima do limite. */
    public SnmpVOs.FaixasExtras salvarFaixas(String texto, Long userId) {
        List<String> faixas = new ArrayList<>();
        for (String linha : Objects.toString(texto, "").split("[\\r\\n,;]+")) {
            String l = linha.replaceAll("#.*", "").strip();
            if (l.isEmpty()) {
                continue;
            }
            String n = Faixas.normalizar(l);
            if (n == null) {
                throw invalidParamException("Faixa inválida: {}", l);
            }
            if (Integer.parseInt(n.substring(n.indexOf('/') + 1)) < MENOR_PREFIXO) {
                throw invalidParamException("A faixa {} é grande demais: use até /{} (1.022 IPs) e divida as maiores", n, MENOR_PREFIXO);
            }
            if (!faixas.contains(n)) {
                faixas.add(n);
            }
        }
        String guardar = faixas.isEmpty() ? null : String.join("\n", faixas);
        int total = ipsDasFaixas(guardar).size();
        if (total > MAXIMO_IPS_FAIXAS) {
            throw invalidParamException("As faixas somam {} IPs; o limite é {}", total, MAXIMO_IPS_FAIXAS);
        }
        jdbcTemplate.update("INSERT INTO cmdb.snmp_config (id, faixas, alterado_por, alterado_em) VALUES (1, ?, ?, now())"
                + " ON CONFLICT (id) DO UPDATE SET faixas = EXCLUDED.faixas, alterado_por = EXCLUDED.alterado_por, alterado_em = now()",
                guardar, userId);
        return faixas();
    }

    private String faixasGuardadas() {
        List<String> l = jdbcTemplate.queryForList("SELECT faixas FROM cmdb.snmp_config WHERE id = 1", String.class);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Os IPs das faixas (sem o endereço de rede e o de broadcast nas faixas até /30) */
    static List<String> ipsDasFaixas(String texto) {
        List<String> ips = new ArrayList<>();
        if (texto == null) {
            return ips;
        }
        for (String linha : texto.split("\\R")) {
            String n = Faixas.normalizar(linha.strip());
            if (n == null) {
                continue;
            }
            int barra = n.indexOf('/');
            int prefixo = Integer.parseInt(n.substring(barra + 1));
            if (prefixo < MENOR_PREFIXO) {
                continue;
            }
            long rede = 0;
            for (String o : n.substring(0, barra).split("\\.")) {
                rede = (rede << 8) | Integer.parseInt(o);
            }
            long tamanho = 1L << (32 - prefixo);
            long ini = prefixo >= 31 ? rede : rede + 1, fim = prefixo >= 31 ? rede + tamanho - 1 : rede + tamanho - 2;
            for (long x = ini; x <= fim && ips.size() <= MAXIMO_IPS_FAIXAS; x++) {
                ips.add(((x >> 24) & 255) + "." + ((x >> 16) & 255) + "." + ((x >> 8) & 255) + "." + (x & 255));
            }
        }
        return ips;
    }

    /**
     * Grava pelo mesmo caminho dos agentes. Um ativo que já existe para este IP/MAC (cadastrado pela descoberta, à mão
     * ou numa varredura anterior) é atualizado; máquina com agente nunca é sobrescrita pelo SNMP.
     */
    Long gravar(String ip, SnmpLeitura.Resultado r) {
        String mac = r.resumo().mac();
        AtivoDO existente = null;
        SnmpAlvoDO alvo = cmdbSnmpAlvoMapper.selectOne(SnmpAlvoDO::getIp, ip);
        if (alvo != null && alvo.getAtivoId() != null) {
            existente = cmdbAtivoMapper.selectById(alvo.getAtivoId());
        }
        if (existente == null && mac != null) {
            existente = cmdbAtivoMapper.selectPorMac(mac);
        }
        RedeDispositivoDO descoberto = mac == null ? null : cmdbRedeDispositivoMapper.selectOne(RedeDispositivoDO::getMac, mac);
        if (descoberto == null) {
            descoberto = cmdbRedeDispositivoMapper.selectOne(new LambdaQueryWrapperX<RedeDispositivoDO>().eq(RedeDispositivoDO::getIp, ip)
                    .orderByDesc(RedeDispositivoDO::getUltimaVez).last("LIMIT 1"));
        }
        if (existente == null && descoberto != null && descoberto.getAtivoId() != null) {
            existente = cmdbAtivoMapper.selectById(descoberto.getAtivoId());
        }
        if (existente == null) {
            existente = cmdbAtivoMapper.selectOne(new LambdaQueryWrapperX<AtivoDO>().eq(AtivoDO::getIp, ip).in(AtivoDO::getOrigem, "manual", "snmp")
                    .ne(AtivoDO::getSituacao, "baixado").last("LIMIT 1"));
        }
        if (existente != null && Set.of("ocs", "glpi_agent").contains(existente.getOrigem())) {
            return null;
        }
        String deviceId = "snmp:" + Optional.ofNullable(r.resumo().numeroSerie()).or(() -> Optional.ofNullable(mac)).orElse(ip);
        if (existente != null && !deviceId.equals(existente.getDeviceId())) {
            // assume o ativo existente (o histórico registra a troca de identificador)
            cmdbAtivoMapper.updateById(AtivoDO.builder().id(existente.getId()).deviceId(deviceId).build());
        }
        List<Normalizacao.Componente> componentes = new ArrayList<>();
        for (SnmpLeitura.Suprimento s : r.suprimentos()) {
            Map<String, String> d = new LinkedHashMap<>();
            putSe(d, "nivel", s.nivel());
            putSe(d, "maximo", s.maximo());
            putSe(d, "percentual", s.percentual());
            componentes.add(new Normalizacao.Componente("suprimento", s.indice() + "|" + s.descricao(),
                    s.descricao() + (s.percentual() == null ? "" : " · " + s.percentual() + "%"), d));
        }
        for (SnmpLeitura.Interface i : r.interfaces()) {
            Map<String, String> d = new LinkedHashMap<>();
            putSe(d, "MACADDR", i.mac());
            putSe(d, "STATUS", i.estado());
            putSe(d, "SPEED", i.velocidade());
            componentes.add(new Normalizacao.Componente("rede", (i.mac() == null ? "" : i.mac()) + "|" + i.indice() + "|" + i.descricao(),
                    i.descricao() + (i.estado() == null ? "" : " · " + i.estado()), d));
        }
        // telefone: o modelo exato (digitado ou lido pelo OID do modelo) não volta a ser o genérico da descrição ("Avaya Phone")
        Normalizacao.Resumo resumo = r.resumo();
        String modeloDoAparelho = resumo.modelo();
        if (existente != null && "telefone".equals(existente.getTipo())) {
            String preciso = OidTelefone.modeloMaisPreciso(existente.getModelo(), existente.getModeloAparelho(), modeloDoAparelho);
            if (preciso != null) {
                resumo = resumo.comModelo(preciso);
            }
        }
        Normalizacao.Resultado n = new Normalizacao.Resultado(resumo, componentes, List.of());
        String versao = "SNMP " + Optional.ofNullable(r.sysObjectId()).orElse("");
        Long id = inventarioAgenteService.gravarResultado(n, deviceId, versao.strip(), "snmp");
        AtivoDO gravado = cmdbAtivoMapper.selectById(id);
        AtivoDO m = AtivoDO.builder().id(id).paginas(r.paginas()).localizacao(InventarioAgenteService.limpar(r.localizacao(), 255))
                .firmware(InventarioAgenteService.limpar(r.firmware(), 100)).modeloAparelho(InventarioAgenteService.limpar(modeloDoAparelho, 255))
                .descricaoSnmp(InventarioAgenteService.limpar(r.descricao(), 500)).build();
        if (r.paginas() != null && r.paginas() >= 0) {
            cmdbLeituraPaginasMapper.gravar(id, LocalDate.now(), r.paginas());
        }
        if (gravado.getDeptId() == null && descoberto != null && descoberto.getDeptId() != null) {
            m.setDeptId(descoberto.getDeptId());
        }
        cmdbAtivoMapper.updateById(m);
        if (descoberto != null && descoberto.getAtivoId() == null) {
            cmdbRedeDispositivoMapper.updateById(RedeDispositivoDO.builder().id(descoberto.getId()).ativoId(id).build());
        }
        return id;
    }

    // ======================================================================================= tela

    /** Quantos IPs a lista não mostra: no máximo {@value #LIMITE_ALVOS} */
    public static final int LIMITE_ALVOS = 500;

    /**
     * IPs consultados, os que responderam primeiro (do mais recente) e depois os mudos. Sem o NULLS LAST o Postgres põe
     * os que nunca responderam no topo, e com mais de 500 mudos os que respondem sumiam da lista.
     *
     * @param situacao respondem | pararam | mudos; vazio = todos
     * @param busca    parte do IP
     */
    public List<SnmpVOs.Alvo> alvosConsultados(String situacao, String busca) {
        return alvosConsultados(situacao, busca, LIMITE_ALVOS);
    }

    private List<SnmpVOs.Alvo> alvosConsultados(String situacao, String busca, int limite) {
        Map<Long, String> creds = cmdbSnmpCredencialMapper.selectList().stream()
                .collect(Collectors.toMap(SnmpCredencialDO::getId, SnmpCredencialDO::getNome));
        LambdaQueryWrapperX<SnmpAlvoDO> q = new LambdaQueryWrapperX<>();
        if ("respondem".equals(situacao)) {
            q.isNotNull(SnmpAlvoDO::getUltimaResposta);
        } else if ("pararam".equals(situacao)) {
            q.isNotNull(SnmpAlvoDO::getUltimaResposta).apply("ultima_tentativa > ultima_resposta");
        } else if ("mudos".equals(situacao)) {
            q.isNull(SnmpAlvoDO::getUltimaResposta);
        }
        String b = busca == null ? "" : busca.trim();
        if (!b.isEmpty()) {
            q.like(SnmpAlvoDO::getIp, b);
        }
        q.last("ORDER BY ultima_resposta DESC NULLS LAST, ultima_tentativa DESC NULLS LAST, ip LIMIT " + limite);
        List<SnmpAlvoDO> l = cmdbSnmpAlvoMapper.selectList(q);
        Set<Long> ids = l.stream().map(SnmpAlvoDO::getAtivoId).filter(Objects::nonNull).collect(Collectors.toSet());
        // ativos pela regra de escopo: quem não vê a unidade do ativo não vê o nome
        Map<Long, AtivoDO> ativos = ids.isEmpty() ? Map.of() : cmdbAtivoMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(AtivoDO::getId, a -> a));
        Map<String, AlvosSnmpExternos.Alvo> deFora = new HashMap<>();
        externos(false).forEach(e -> deFora.putIfAbsent(e.ip(), e));
        return l.stream().map(a -> {
            SnmpVOs.Alvo vo = new SnmpVOs.Alvo();
            vo.setIp(a.getIp());
            AlvosSnmpExternos.Alvo e = deFora.get(a.getIp());
            if (e != null) {
                vo.setOrigem(e.origem() + (e.nome() == null ? "" : " · " + e.nome()));
            }
            vo.setCredencial(a.getCredencialId() == null ? null : creds.get(a.getCredencialId()));
            AtivoDO at = a.getAtivoId() == null ? null : ativos.get(a.getAtivoId());
            vo.setAtivoId(at == null ? null : at.getId());
            vo.setAtivoNome(at == null ? null : at.getNome());
            vo.setAtivoTipo(at == null ? null : at.getTipo());
            vo.setUltimaTentativa(a.getUltimaTentativa());
            vo.setUltimaResposta(a.getUltimaResposta());
            vo.setErro(a.getErro());
            return vo;
        }).toList();
    }

    public SnmpVOs.ResumoAlvos resumoAlvos() {
        SnmpVOs.ResumoAlvos r = new SnmpVOs.ResumoAlvos();
        jdbcTemplate.query("SELECT count(*) AS total, count(ultima_resposta) AS respondem,"
                + " count(*) FILTER (WHERE ultima_resposta IS NOT NULL AND ultima_tentativa > ultima_resposta) AS pararam"
                + " FROM cmdb.snmp_alvo WHERE deleted = 0", rs -> {
            r.setTotal(rs.getLong("total"));
            r.setRespondem(rs.getLong("respondem"));
            r.setPararam(rs.getLong("pararam"));
            r.setMudos(r.getTotal() - r.getRespondem());
        });
        return r;
    }

    /** Planilha dos IPs consultados, com o mesmo filtro da tela, sem limite de 500 (credenciais só pelo nome). */
    public List<cn.iocoder.yudao.framework.excel.core.util.Planilha.Aba> planilhaAlvos(String situacao, String busca) {
        List<List<Object>> linhas = new ArrayList<>();
        for (SnmpVOs.Alvo a : alvosConsultados(situacao, busca, 100000)) {
            linhas.add(Arrays.asList(a.getIp(), Objects.toString(a.getAtivoNome(), ""), Objects.toString(a.getAtivoTipo(), ""),
                    a.getOrigem() == null ? "inventário" : a.getOrigem(), Objects.toString(a.getCredencial(), ""),
                    cn.iocoder.yudao.framework.excel.core.util.Planilha.dataHora(a.getUltimaResposta()),
                    cn.iocoder.yudao.framework.excel.core.util.Planilha.dataHora(a.getUltimaTentativa()), Objects.toString(a.getErro(), "")));
        }
        return List.of(new cn.iocoder.yudao.framework.excel.core.util.Planilha.Aba("IPs consultados",
                List.of("IP", "Ativo", "Tipo", "De onde veio", "Credencial", "Última resposta", "Última tentativa", "Erro"), linhas));
    }

    private static void putSe(Map<String, String> m, String k, Object v) {
        if (v != null) {
            m.put(k, String.valueOf(v));
        }
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String cortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

}
