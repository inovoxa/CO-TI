package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.ImportacaoVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.TelefoneOidVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.TelefoneOidDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbTelefoneOidMapper;
import cn.iocoder.yudao.module.inventario.dominio.OidTelefone;
import cn.iocoder.yudao.module.inventario.dominio.SnmpLeitura;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.FIRMWARE;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.MODELO;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.NUMERO;
import static cn.iocoder.yudao.module.inventario.dominio.OidTelefone.SERIE;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.TELEFONES_PLANILHA_INVALIDA;

/**
 * Número (ramal), nº de série, modelo exato, firmware e gateway que o próprio telefone informa por SNMP. O gateway vem
 * da rota padrão (MIB padrão). Os outros ficam em OIDs que mudam de fabricante para fabricante: o OID de cada modelo é
 * aprendido num aparelho cujo valor já se sabe (ramal, série, modelo ou firmware digitado, ou da planilha) e serve para
 * todos os outros do mesmo modelo. A chave do modelo é o que o aparelho informa ("Avaya Phone"), que não muda quando o
 * campo Modelo recebe o modelo exato. A equipe pode também informar o OID à mão.
 */
@Service
@Slf4j
public class TelefoneOidService {

    /** Variáveis lidas, no máximo, da árvore dos fabricantes ao aprender (a de um telefone tem algumas centenas) */
    static final int LIMITE_ARVORE = 5000;
    static final int LIMITE_PLANILHA = 2000;

    static final List<String> COLUNAS = List.of("Modelo", "Campo", "OID", "Origem", "Gravado por");
    static final Map<String, String> TITULOS = Map.of("modelo", "modelo", "campo", "campo", "oid", "oid", "origem", "origem");
    /** Campo do histórico do aparelho em que a equipe digita o valor de onde cada OID é aprendido */
    private static final Map<String, String> CAMPO_HISTORICO = Map.of(NUMERO, "ramal", SERIE, "numero_serie", MODELO, "modelo",
            FIRMWARE, "firmware");
    private static final Map<String, String> CAMPOS = Map.of(NUMERO, "Número", SERIE, "Nº de série", MODELO, "Modelo exato", FIRMWARE, "Firmware");

    @Resource
    private CmdbTelefoneOidMapper cmdbTelefoneOidMapper;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private InventarioAgenteService inventarioAgenteService;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private AdminUserMapper adminUserMapper;

    // ======================================================================================= leitura do aparelho

    /** A árvore SNMP do aparelho, lida só se for preciso aprender (e uma vez só por consulta). */
    private static final class Arvore {
        private final SnmpCliente cliente;
        private final String ip;
        private final SnmpCliente.Credencial credencial;
        private final SnmpLeitura.Dados dados;
        private Map<String, String> lida;

        Arvore(SnmpCliente cliente, String ip, SnmpCliente.Credencial credencial, SnmpLeitura.Dados dados) {
            this.cliente = cliente;
            this.ip = ip;
            this.credencial = credencial;
            this.dados = dados;
        }

        Map<String, String> toda() {
            if (lida == null) {
                lida = new LinkedHashMap<>();
                // o nome e a localização às vezes são o ramal (provisionamento da central)
                for (String oid : List.of(SnmpLeitura.SYS_NAME, SnmpLeitura.SYS_LOCATION, SnmpLeitura.SYS_CONTACT)) {
                    String v = dados.v(oid);
                    if (v != null) {
                        lida.put(oid, v);
                    }
                }
                try {
                    cliente.tabelas(ip, credencial, List.of(OidTelefone.RAIZ_FABRICANTES), LIMITE_ARVORE).getOrDefault(OidTelefone.RAIZ_FABRICANTES, Map.of())
                            .forEach((sufixo, v) -> lida.put(OidTelefone.RAIZ_FABRICANTES + "." + sufixo, v));
                } catch (IOException | RuntimeException e) {
                    log.warn("[snmp] telefone {}: não foi possível ler a árvore dos fabricantes: {}", ip, e.getMessage());
                }
            }
            return lida;
        }

        String valor(String oid) {
            if (lida != null && lida.containsKey(oid)) {
                return lida.get(oid);
            }
            String v = dados.v(oid);
            if (v != null) {
                return v;
            }
            try {
                SnmpCliente.Valor x = cliente.valor(ip, credencial, oid);
                return x == null ? null : x.texto();
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
    }

    /**
     * Depois de gravar um ativo pelo SNMP: se é telefone, lê o gateway, o número, o modelo exato e (quando a MIB padrão
     * não trouxe) a série e o firmware. Falhar aqui não atrapalha a varredura.
     */
    void aplicar(SnmpCliente cliente, String ip, SnmpCliente.Credencial credencial, Long ativoId, SnmpLeitura.Resultado r,
                 SnmpLeitura.Dados dados) {
        try {
            AtivoDO a = cmdbAtivoMapper.selectById(ativoId);
            if (a == null || !"telefone".equals(a.getTipo())) {
                return;
            }
            Arvore arvore = new Arvore(cliente, ip, credencial, dados);
            LocalDateTime agora = LocalDateTime.now();
            String gw = OidTelefone.gateway(arvore.valor(OidTelefone.GATEWAY));
            if (gw != null && !gw.equals(a.getGateway())) {
                cmdbAtivoMapper.updateById(AtivoDO.builder().id(a.getId()).gateway(gw).build());
            }
            // a chave é o modelo como o aparelho informa: o campo Modelo pode já ser o exato
            String doAparelho = r.resumo().modelo();
            String chave = OidTelefone.chaveModelo(doAparelho);
            if (chave == null) {
                return;
            }
            // ramal que veio do próprio aparelho não ensina nada: só o digitado ou o da planilha
            String conhecido = "snmp".equals(a.getRamalOrigem()) ? null : vazio(a.getRamal());
            String numero = ler(NUMERO, chave, a, conhecido, arvore, agora);
            if (numero != null) {
                String antes = vazio(a.getRamal());
                cmdbAtivoMapper.updateById(AtivoDO.builder().id(a.getId()).ramal(numero).ramalOrigem("snmp").build());
                if (!numero.equals(antes)) {
                    inventarioAgenteService.registrar(a.getId(), agora, "campo", "ramal", antes, numero + " (lido do aparelho)");
                }
            }
            if (r.resumo().numeroSerie() == null) {
                String serie = ler(SERIE, chave, a, vazio(a.getNumeroSerie()), arvore, agora);
                if (serie != null && !serie.equalsIgnoreCase(Objects.toString(a.getNumeroSerie(), ""))) {
                    cmdbAtivoMapper.updateById(AtivoDO.builder().id(a.getId()).numeroSerie(InventarioAgenteService.limpar(serie, 100)).build());
                    inventarioAgenteService.registrar(a.getId(), agora, "campo", "numero_serie", vazio(a.getNumeroSerie()), serie);
                }
            }
            // modelo exato: o conhecido é o do campo, quando é mais preciso que o que o aparelho diz (digitado ou já lido)
            String modelo = ler(MODELO, chave, a, OidTelefone.modeloMaisPreciso(a.getModelo(), a.getModeloAparelho(), doAparelho), arvore, agora);
            if (modelo != null && !chave.equals(OidTelefone.chaveModelo(modelo)) && !modelo.equalsIgnoreCase(Objects.toString(a.getModelo(), "").strip())) {
                cmdbAtivoMapper.updateById(AtivoDO.builder().id(a.getId()).modelo(InventarioAgenteService.limpar(modelo, 255)).build());
                inventarioAgenteService.registrar(a.getId(), agora, "campo", "modelo", vazio(a.getModelo()), modelo + " (lido do aparelho)");
            }
            if (r.firmware() == null) {
                String firmware = ler(FIRMWARE, chave, a, vazio(a.getFirmware()), arvore, agora);
                if (firmware != null && !firmware.equals(a.getFirmware())) {
                    cmdbAtivoMapper.updateById(AtivoDO.builder().id(a.getId()).firmware(InventarioAgenteService.limpar(firmware, 100)).build());
                    inventarioAgenteService.registrar(a.getId(), agora, "campo", "firmware", vazio(a.getFirmware()), firmware + " (lido do aparelho)");
                }
            }
        } catch (RuntimeException e) {
            log.warn("[snmp] telefone {}: número/série/gateway não lidos: {}", ip, e.getMessage());
        }
    }

    /**
     * O valor do campo pelo OID do modelo; sem OID, aprende com este aparelho se o valor dele é conhecido.
     *
     * @param conhecido o que a equipe já sabe deste aparelho (ramal digitado, série da planilha); nulo se nada
     * @return o valor a gravar, ou nulo para não mexer
     */
    private String ler(String campo, String chave, AtivoDO a, String conhecido, Arvore arvore, LocalDateTime agora) {
        synchronized (("cmdb-tel-oid:" + chave + "|" + campo).intern()) {
            TelefoneOidDO e = buscar(chave, campo);
            if (e != null && e.getOid() != null) {
                String bruto = arvore.valor(e.getOid());
                String lido = OidTelefone.extrair(campo, bruto);
                if (conhecido == null) {
                    return lido;
                }
                if (OidTelefone.bate(campo, bruto, conhecido)) {
                    if (!Objects.equals(e.getAprendidoDe(), a.getId())) {
                        cmdbTelefoneOidMapper.updateById(TelefoneOidDO.builder().id(e.getId())
                                .confirmacoes(Optional.ofNullable(e.getConfirmacoes()).orElse(0) + 1).build());
                    }
                    return lido;
                }
                // OID informado à mão ou já confirmado por outro aparelho: vale o que o aparelho diz
                if (lido != null && ("manual".equals(e.getOrigem()) || Optional.ofNullable(e.getConfirmacoes()).orElse(0) > 0)) {
                    return lido;
                }
                if ("manual".equals(e.getOrigem())) {
                    return null;
                }
                // ainda sem confirmação e este aparelho discorda: aprende de novo com ele
            }
            if (conhecido == null) {
                return null;
            }
            List<String> deste = OidTelefone.candidatos(campo, arvore.toda(), conhecido);
            if (deste.isEmpty()) {
                log.info("[snmp] telefone {} ({}): nenhum OID devolve o {} {}", a.getIp(), chave, CAMPOS.get(campo).toLowerCase(Locale.ROOT),
                        conhecido);
                return null;
            }
            List<String> antes = e == null ? List.of() : OidTelefone.lerCandidatos(e.getCandidatos());
            List<String> juntos = OidTelefone.juntar(antes, deste);
            boolean confirmou = !antes.isEmpty() && juntos != deste;
            TelefoneOidDO novo = TelefoneOidDO.builder().modelo(chave).campo(campo).oid(juntos.get(0)).origem("aprendido")
                    .candidatos(OidTelefone.guardarCandidatos(juntos)).aprendidoDe(a.getId()).aprendidoEm(agora)
                    .confirmacoes(confirmou ? Optional.ofNullable(e.getConfirmacoes()).orElse(0) + 1 : 0).build();
            if (e == null) {
                try {
                    cmdbTelefoneOidMapper.insert(novo);
                } catch (DuplicateKeyException dup) {
                    return null; // outra instância aprendeu ao mesmo tempo: fica para a próxima varredura
                }
            } else {
                novo.setId(e.getId());
                cmdbTelefoneOidMapper.updateById(novo);
            }
            log.info("[snmp] telefone {} ({}): OID do {} aprendido: {} ({} candidato(s))", a.getIp(), chave,
                    CAMPOS.get(campo).toLowerCase(Locale.ROOT), juntos.get(0), juntos.size());
            return OidTelefone.extrair(campo, arvore.valor(juntos.get(0)));
        }
    }

    private TelefoneOidDO buscar(String chave, String campo) {
        return cmdbTelefoneOidMapper.selectOne(new LambdaQueryWrapperX<TelefoneOidDO>().eq(TelefoneOidDO::getModelo, chave)
                .eq(TelefoneOidDO::getCampo, campo).last("LIMIT 1"));
    }

    // ======================================================================================= tela

    /**
     * Os modelos de telefone do inventário (e os que só têm OID guardado), com os OIDs. O modelo é o que o aparelho
     * informa; os exatos que já se sabem dele vêm à parte.
     */
    public List<TelefoneOidVOs.Modelo> modelos() {
        Map<String, TelefoneOidVOs.Modelo> porChave = new TreeMap<>();
        jdbcTemplate.query("SELECT lower(regexp_replace(trim(m), '\\s+', ' ', 'g')) AS chave, mode() WITHIN GROUP (ORDER BY m) AS modelo,"
                + " mode() WITHIN GROUP (ORDER BY fabricante) AS fabricante, count(*) AS total,"
                + " string_agg(DISTINCT trim(modelo), ', ') FILTER (WHERE lower(trim(modelo)) <> lower(trim(m))) AS exatos,"
                + " count(*) FILTER (WHERE ramal_origem = 'snmp' AND coalesce(ramal, '') <> '') AS do_aparelho,"
                + " count(*) FILTER (WHERE coalesce(ramal_origem, 'manual') = 'manual' AND coalesce(trim(ramal), '') <> '') AS conhecido"
                + " FROM (SELECT *, coalesce(nullif(trim(modelo_aparelho), ''), modelo) AS m FROM cmdb.ativo"
                + "  WHERE tipo = 'telefone' AND deleted = 0 AND situacao <> 'baixado') t WHERE coalesce(trim(m), '') <> ''"
                + " GROUP BY 1", rs -> {
            TelefoneOidVOs.Modelo m = new TelefoneOidVOs.Modelo();
            m.setModelo(rs.getString("modelo"));
            m.setFabricante(rs.getString("fabricante"));
            m.setTelefones(rs.getLong("total"));
            m.setNumeroDoAparelho(rs.getLong("do_aparelho"));
            m.setNumeroConhecido(rs.getLong("conhecido"));
            m.setExatos(rs.getString("exatos"));
            porChave.put(rs.getString("chave"), m);
        });
        List<TelefoneOidDO> entradas = cmdbTelefoneOidMapper.selectList();
        Set<Long> ativos = new HashSet<>();
        entradas.forEach(e -> Optional.ofNullable(e.getAprendidoDe()).ifPresent(ativos::add));
        Map<Long, String> nomes = new HashMap<>();
        if (!ativos.isEmpty()) {
            cmdbAtivoMapper.selectByIds(ativos).forEach(a -> nomes.put(a.getId(), a.getNome() + (a.getIp() == null ? "" : " (" + a.getIp() + ")")));
        }
        Map<Long, Gravacao> gravacoes = gravacoes(entradas);
        for (TelefoneOidDO e : entradas) {
            TelefoneOidVOs.Modelo m = porChave.computeIfAbsent(e.getModelo(), k -> {
                TelefoneOidVOs.Modelo x = new TelefoneOidVOs.Modelo();
                x.setModelo(k);
                return x;
            });
            TelefoneOidVOs.Campo c = new TelefoneOidVOs.Campo();
            c.setId(e.getId());
            c.setOid(e.getOid());
            c.setOrigem(e.getOrigem());
            c.setConfirmacoes(Optional.ofNullable(e.getConfirmacoes()).orElse(0));
            c.setCandidatos(OidTelefone.lerCandidatos(e.getCandidatos()));
            c.setAprendidoDe(e.getAprendidoDe() == null ? null : nomes.get(e.getAprendidoDe()));
            c.setAprendidoEm(e.getAprendidoEm());
            Optional.ofNullable(gravacoes.get(e.getId())).ifPresent(g -> {
                c.setGravadoPor(g.quem());
                c.setGravadoEm(g.quando());
            });
            switch (e.getCampo()) {
                case NUMERO -> m.setNumero(c);
                case SERIE -> m.setSerie(c);
                case MODELO -> m.setModeloExato(c);
                default -> m.setFirmware(c);
            }
        }
        return new ArrayList<>(porChave.values());
    }

    private record Gravacao(String quem, LocalDateTime quando) {
    }

    /**
     * Quem gravou cada OID. Informado: quem salvou por último (o updater da linha). Aprendido: quem digitou o valor no
     * aparelho de onde o CTI aprendeu, lido do histórico dele (a última alteração feita por uma pessoa até o aprendizado).
     */
    private Map<Long, Gravacao> gravacoes(List<TelefoneOidDO> entradas) {
        Map<Long, Long> usuarioDe = new HashMap<>();
        Map<Long, LocalDateTime> quandoDe = new HashMap<>();
        for (TelefoneOidDO e : entradas) {
            if ("manual".equals(e.getOrigem())) {
                Long u = numero(e.getUpdater());
                if (u == null) {
                    u = numero(e.getCreator());
                }
                if (u != null) {
                    usuarioDe.put(e.getId(), u);
                    quandoDe.put(e.getId(), e.getUpdateTime());
                }
            } else if (e.getAprendidoDe() != null && CAMPO_HISTORICO.containsKey(e.getCampo())) {
                jdbcTemplate.query("SELECT user_id, quando FROM cmdb.historico WHERE ativo_id = ? AND campo = ? AND user_id IS NOT NULL"
                                + " AND quando <= coalesce(?, now()) ORDER BY quando DESC, id DESC LIMIT 1",
                        rs -> {
                            usuarioDe.put(e.getId(), rs.getLong("user_id"));
                            quandoDe.put(e.getId(), rs.getTimestamp("quando").toLocalDateTime());
                        },
                        e.getAprendidoDe(), CAMPO_HISTORICO.get(e.getCampo()),
                        e.getAprendidoEm() == null ? null : java.sql.Timestamp.valueOf(e.getAprendidoEm()));
            }
        }
        if (usuarioDe.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> nomes = new HashMap<>();
        adminUserMapper.selectByIds(new HashSet<>(usuarioDe.values())).forEach(u -> nomes.put(u.getId(), nomeDe(u)));
        Map<Long, Gravacao> r = new HashMap<>();
        usuarioDe.forEach((id, u) -> r.put(id, new Gravacao(nomes.getOrDefault(u, "#" + u), quandoDe.get(id))));
        return r;
    }

    private static String nomeDe(AdminUserDO u) {
        return u.getNickname() == null || u.getNickname().isBlank() ? u.getUsername() : u.getNickname();
    }

    private static Long numero(String s) {
        return s != null && s.matches("\\d{1,18}") ? Long.valueOf(s) : null;
    }

    /** OID informado pela equipe; vazio esquece o que havia e o modelo volta a aprender. */
    public void salvar(TelefoneOidVOs.SalvarReq req) {
        String chave = OidTelefone.chaveModelo(req.getModelo());
        String oid = vazio(req.getOid());
        if (oid != null && oid.startsWith(".")) {
            oid = oid.substring(1);
        }
        if (oid != null && !OidTelefone.oidValido(oid)) {
            throw invalidParamException("OID inválido: {} (use o formato 1.3.6.1.4.1...)", req.getOid());
        }
        gravar(chave, req.getCampo(), oid);
    }

    private void gravar(String chave, String campo, String oid) {
        synchronized (("cmdb-tel-oid:" + chave + "|" + campo).intern()) {
            TelefoneOidDO e = buscar(chave, campo);
            if (oid == null) {
                if (e != null) {
                    cmdbTelefoneOidMapper.deleteById(e.getId());
                }
                return;
            }
            TelefoneOidDO m = TelefoneOidDO.builder().modelo(chave).campo(campo).oid(oid).origem("manual").confirmacoes(0).build();
            if (e == null) {
                cmdbTelefoneOidMapper.insert(m);
            } else {
                m.setId(e.getId());
                cmdbTelefoneOidMapper.updateById(m);
                // candidatos e de onde aprendeu deixam de valer
                cmdbTelefoneOidMapper.update(null, new LambdaUpdateWrapper<TelefoneOidDO>().eq(TelefoneOidDO::getId, e.getId())
                        .set(TelefoneOidDO::getCandidatos, null).set(TelefoneOidDO::getAprendidoDe, null).set(TelefoneOidDO::getAprendidoEm, null));
            }
        }
    }

    // ======================================================================================= planilha

    public List<Planilha.Aba> exportar() {
        List<List<Object>> linhas = new ArrayList<>();
        for (TelefoneOidVOs.Modelo m : modelos()) {
            for (Map.Entry<String, TelefoneOidVOs.Campo> c : campos(m).entrySet()) {
                if (c.getValue() != null && c.getValue().getOid() != null) {
                    linhas.add(Arrays.asList(m.getModelo(), CAMPOS.get(c.getKey()), c.getValue().getOid(),
                            "manual".equals(c.getValue().getOrigem()) ? "Informado" : "Aprendido",
                            Objects.toString(c.getValue().getGravadoPor(), "")));
                }
            }
        }
        return List.of(new Planilha.Aba("OIDs de telefone", COLUNAS, linhas));
    }

    private static Map<String, TelefoneOidVOs.Campo> campos(TelefoneOidVOs.Modelo m) {
        Map<String, TelefoneOidVOs.Campo> l = new LinkedHashMap<>();
        l.put(NUMERO, m.getNumero());
        l.put(SERIE, m.getSerie());
        l.put(MODELO, m.getModeloExato());
        l.put(FIRMWARE, m.getFirmware());
        return l;
    }

    private record Linha(String chave, String modelo, String campo, String oid) {
    }

    private record Plano(List<Linha> gravar, ImportacaoVOs.Previa previa) {
    }

    public ImportacaoVOs.Previa analisar(InputStream arquivo) {
        return planejar(arquivo).previa();
    }

    /** Grava as linhas novas e alteradas; os OIDs ausentes do arquivo só saem se estiverem em removerIds. */
    public ImportacaoVOs.Resultado importar(InputStream arquivo, List<Long> removerIds) {
        Plano p = planejar(arquivo);
        ImportacaoVOs.Resultado r = new ImportacaoVOs.Resultado();
        for (Linha l : p.gravar()) {
            gravar(l.chave(), l.campo(), l.oid());
        }
        r.setAdicionados(p.previa().getNovos().size());
        r.setAtualizados(p.previa().getAlterados().size());
        r.setSemMudanca(p.previa().getSemMudanca());
        r.setRecusados(p.previa().getRecusados());
        if (removerIds != null) {
            Set<Long> podem = new HashSet<>();
            p.previa().getAusentes().forEach(i -> podem.add(i.getId()));
            for (Long id : removerIds) {
                if (podem.contains(id)) {
                    cmdbTelefoneOidMapper.deleteById(id);
                    r.setRemovidos(r.getRemovidos() + 1);
                }
            }
        }
        return r;
    }

    private Plano planejar(InputStream arquivo) {
        List<Planilha.Linha> linhas;
        try {
            linhas = Planilha.ler(arquivo, TITULOS, "oid", LIMITE_PLANILHA);
        } catch (IOException e) {
            throw exception(TELEFONES_PLANILHA_INVALIDA, "envie um arquivo .xlsx com as colunas Modelo, Campo e OID (a planilha exportada serve)");
        }
        ImportacaoVOs.Previa previa = new ImportacaoVOs.Previa();
        List<Linha> gravar = new ArrayList<>();
        Map<String, TelefoneOidDO> atuais = new HashMap<>();
        cmdbTelefoneOidMapper.selectList().forEach(e -> atuais.put(e.getModelo() + "|" + e.getCampo(), e));
        Set<String> vistos = new HashSet<>();
        for (Planilha.Linha l : linhas) {
            String modelo = vazio(l.campos().get("modelo"));
            String chave = OidTelefone.chaveModelo(modelo);
            String campo = campoDoTitulo(l.campos().get("campo"));
            String oid = vazio(l.campos().get("oid"));
            if (oid != null && oid.startsWith(".")) {
                oid = oid.substring(1);
            }
            if (chave == null || campo == null || !OidTelefone.oidValido(oid)) {
                previa.setRecusados(previa.getRecusados() + 1);
                previa.getErros().add("Linha " + l.numero() + ": " + (chave == null ? "sem modelo" : campo == null
                        ? "campo deve ser Número, Nº de série, Modelo exato ou Firmware" : "OID inválido"));
                continue;
            }
            if (!vistos.add(chave + "|" + campo)) {
                previa.setRecusados(previa.getRecusados() + 1);
                previa.getErros().add("Linha " + l.numero() + ": " + modelo + " / " + CAMPOS.get(campo) + " repetido no arquivo");
                continue;
            }
            TelefoneOidDO e = atuais.get(chave + "|" + campo);
            ImportacaoVOs.Item item = new ImportacaoVOs.Item();
            item.setNome(modelo + " · " + CAMPOS.get(campo));
            if (e == null) {
                item.getMudancas().add(new ImportacaoVOs.Mudanca("OID", null, oid));
                previa.getNovos().add(item);
            } else if (!oid.equals(e.getOid()) || !"manual".equals(e.getOrigem())) {
                item.setId(e.getId());
                item.getMudancas().add(new ImportacaoVOs.Mudanca("OID", e.getOid(), oid));
                previa.getAlterados().add(item);
            } else {
                previa.setSemMudanca(previa.getSemMudanca() + 1);
                continue;
            }
            gravar.add(new Linha(chave, modelo, campo, oid));
        }
        for (TelefoneOidDO e : atuais.values()) {
            if (e.getOid() != null && !vistos.contains(e.getModelo() + "|" + e.getCampo())) {
                ImportacaoVOs.Item item = new ImportacaoVOs.Item();
                item.setId(e.getId());
                item.setNome(e.getModelo() + " · " + CAMPOS.get(e.getCampo()));
                item.getMudancas().add(new ImportacaoVOs.Mudanca("OID", e.getOid(), null));
                item.setAviso("Sem o OID, o modelo volta a aprender pela próxima varredura");
                previa.getAusentes().add(item);
            }
        }
        return new Plano(gravar, previa);
    }

    /** "Número", "numero", "ramal" → numero; "Nº de série", "serie" → serie; "Modelo exato" → modelo; "Firmware", "Versão" → firmware */
    static String campoDoTitulo(String s) {
        String t = Planilha.titulo(Objects.toString(s, ""));
        if (t.isEmpty()) {
            return null;
        }
        if (t.startsWith("num") && !t.contains("serie") || t.equals("ramal") || t.equals("telefone")) {
            return NUMERO;
        }
        if (t.startsWith("modelo")) {
            return MODELO;
        }
        if (t.contains("firmware") || t.startsWith("versao")) {
            return FIRMWARE;
        }
        return t.contains("serie") || t.equals("ns") ? SERIE : null;
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

}
