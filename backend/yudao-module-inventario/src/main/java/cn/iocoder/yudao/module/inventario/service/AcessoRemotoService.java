package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.cofre.service.CofreService;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AcessoRemotoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AcessoRemotoPerfilDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.HistoricoAtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.AcessoRemotoPerfilMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbHistoricoMapper;
import cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto;
import cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto.Programa;
import cn.iocoder.yudao.module.inventario.dominio.Redes;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.ACESSO_REMOTO_INVALIDO;

/**
 * Acesso remoto a partir do inventário.
 * <ul>
 *   <li>Os perfis dizem o programa (VNC, Aspia, RustDesk, RDP...), a porta e qual segredo do cofre usar.</li>
 *   <li>O botão da ficha registra quem pediu acesso a qual máquina e devolve um ticket de uso único (60 s).</li>
 *   <li>O lançador instalado no computador do técnico abre {@code cti-acesso://} e troca o ticket pela conexão: a senha
 *       vai do cofre direto para o programa, sem passar pela tela. Sem o lançador, o botão continua copiando o IP.</li>
 * </ul>
 */
@Service
public class AcessoRemotoService {

    /** Quem pode pedir acesso: a mesma permissão do botão na ficha */
    static final String PERMISSAO = "inventario:ativo:update";
    static final String CHAVE_TICKET = "coti:acesso-remoto:ticket:";
    static final Duration VALIDADE = Duration.ofSeconds(60);
    private static final Pattern TICKET = Pattern.compile("^[A-Za-z0-9_-]{40,60}$");
    private static final SecureRandom ALEATORIO = new SecureRandom();

    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbHistoricoMapper cmdbHistoricoMapper;
    @Resource
    private AcessoRemotoPerfilMapper perfilMapper;
    @Resource
    private AuditoriaService auditoria;
    @Resource
    private CofreService cofreService;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private StringRedisTemplate redis;

    // ------------------------------------------------------------------ perfis

    public List<AcessoRemotoVOs.Perfil> listar(boolean soAtivos) {
        List<AcessoRemotoPerfilDO> l = perfilMapper.selectList(new LambdaQueryWrapperX<AcessoRemotoPerfilDO>()
                .eqIfPresent(AcessoRemotoPerfilDO::getAtivo, soAtivos ? Boolean.TRUE : null)
                .orderByAsc(AcessoRemotoPerfilDO::getOrdem).orderByAsc(AcessoRemotoPerfilDO::getNome));
        Set<Long> segredos = new HashSet<>();
        l.forEach(p -> {
            segredos.add(p.getSegredoId());
            segredos.add(p.getRoteadorSegredoId());
        });
        Map<Long, String> nomes = cofreService.nomes(segredos);
        return l.stream().map(p -> {
            AcessoRemotoVOs.Perfil v = new AcessoRemotoVOs.Perfil();
            v.setId(p.getId());
            v.setNome(p.getNome());
            v.setPrograma(p.getPrograma());
            v.setProgramaRotulo(Programa.de(p.getPrograma()).map(x -> x.rotulo).orElse(p.getPrograma()));
            v.setPorta(p.getPorta());
            v.setSegredoId(p.getSegredoId());
            v.setSegredoNome(nomes.get(p.getSegredoId()));
            v.setRoteadorEndereco(p.getRoteadorEndereco());
            v.setRoteadorPorta(p.getRoteadorPorta());
            v.setRoteadorSegredoId(p.getRoteadorSegredoId());
            v.setRoteadorSegredoNome(nomes.get(p.getRoteadorSegredoId()));
            v.setFaixas(p.getFaixas());
            v.setOrdem(p.getOrdem());
            v.setAtivo(p.getAtivo());
            return v;
        }).toList();
    }

    public List<AcessoRemotoPerfilDO> todos() {
        return perfilMapper.selectList(new LambdaQueryWrapperX<AcessoRemotoPerfilDO>().orderByAsc(AcessoRemotoPerfilDO::getOrdem));
    }

    public Long salvar(AcessoRemotoVOs.PerfilSalvar v) {
        Programa programa = Programa.de(v.getPrograma())
                .orElseThrow(() -> exception(ACESSO_REMOTO_INVALIDO, "programa desconhecido: " + v.getPrograma()));
        String nome = v.getNome().strip();
        AcessoRemotoPerfilDO mesmoNome = perfilMapper.selectOne(new LambdaQueryWrapperX<AcessoRemotoPerfilDO>()
                .apply("lower(nome) = lower({0})", nome).last("LIMIT 1"));
        if (mesmoNome != null && !mesmoNome.getId().equals(v.getId())) {
            throw exception(ACESSO_REMOTO_INVALIDO, "já existe um perfil chamado " + nome);
        }
        String roteador = vazioNulo(v.getRoteadorEndereco());
        if (roteador != null && (programa != Programa.ASPIA || !ComandoAcessoRemoto.enderecoValido(roteador))) {
            throw exception(ACESSO_REMOTO_INVALIDO, programa != Programa.ASPIA ? "roteador só vale para o Aspia" : "endereço do roteador inválido");
        }
        String faixas = normalizarFaixas(v.getFaixas());
        AcessoRemotoPerfilDO d = AcessoRemotoPerfilDO.builder().id(v.getId()).nome(nome).programa(programa.chave).porta(v.getPorta())
                .segredoId(v.getSegredoId()).roteadorEndereco(roteador)
                .roteadorPorta(roteador == null ? null : (v.getRoteadorPorta() == null ? 8060 : v.getRoteadorPorta()))
                .roteadorSegredoId(roteador == null ? null : v.getRoteadorSegredoId()).faixas(faixas)
                .ordem(v.getOrdem() == null ? 0 : v.getOrdem()).ativo(v.getAtivo() == null || v.getAtivo()).build();
        if (d.getId() == null) {
            perfilMapper.insert(d);
        } else {
            if (perfilMapper.selectById(d.getId()) == null) {
                throw exception(ACESSO_REMOTO_INVALIDO, "perfil não encontrado");
            }
            perfilMapper.updateById(d);
        }
        return d.getId();
    }

    public void excluir(Long id) {
        perfilMapper.deleteById(id);
    }

    /** Uma faixa CIDR por linha (aceita vírgula e ponto e vírgula); recusa o que não for faixa. */
    static String normalizarFaixas(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        List<String> l = new ArrayList<>();
        for (String f : texto.split("[\\s,;]+")) {
            if (f.isBlank()) {
                continue;
            }
            if (!f.matches("^[0-9a-fA-F:.]+(/\\d{1,3})?$") || !Redes.permitido(f.replaceAll("/.*", ""), List.of(f))) {
                throw exception(ACESSO_REMOTO_INVALIDO, "faixa inválida: " + f + " (use o formato 10.20.0.0/16)");
            }
            if (!l.contains(f)) {
                l.add(f);
            }
        }
        return l.isEmpty() ? null : String.join("\n", l);
    }

    public static List<AcessoRemotoVOs.ProgramaInfo> programas() {
        return Arrays.stream(Programa.values()).map(p -> new AcessoRemotoVOs.ProgramaInfo(p.chave, p.rotulo, p.portaPadrao, p.pedeUsuario, p.aceitaSenha)).toList();
    }

    // ------------------------------------------------------------------ botão da ficha

    /** Perfis ativos, com o sugerido para a máquina: o primeiro cuja faixa contém o IP; sem faixa que case, o primeiro da lista. */
    public List<AcessoRemotoVOs.Opcao> opcoes(Long ativoId) {
        AtivoDO a = ativoId == null ? null : cmdbAtivoMapper.selectById(ativoId);
        String ip = a == null || a.getIp() == null ? "" : a.getIp().trim();
        List<AcessoRemotoPerfilDO> perfis = perfilMapper.selectList(new LambdaQueryWrapperX<AcessoRemotoPerfilDO>()
                .eq(AcessoRemotoPerfilDO::getAtivo, true).orderByAsc(AcessoRemotoPerfilDO::getOrdem).orderByAsc(AcessoRemotoPerfilDO::getNome));
        Long sugerido = perfis.stream().filter(p -> p.getFaixas() != null && !ip.isEmpty()
                        && Redes.permitido(ip, Arrays.asList(p.getFaixas().split("\n"))))
                .map(AcessoRemotoPerfilDO::getId).findFirst()
                .orElse(perfis.isEmpty() ? null : perfis.get(0).getId());
        return perfis.stream().map(p -> new AcessoRemotoVOs.Opcao(p.getId(), p.getNome(), p.getPrograma(),
                Programa.de(p.getPrograma()).map(x -> x.rotulo).orElse(p.getPrograma()), p.getId().equals(sugerido),
                p.getSegredoId() == null || !Programa.de(p.getPrograma()).map(x -> x.aceitaSenha).orElse(true))).toList();
    }

    /**
     * Registra o pedido (auditoria e histórico do ativo) e devolve o IP e, com perfil, o ticket para o lançador. O escopo
     * de unidade vale (mapper): quem não vê a máquina não pede acesso a ela.
     */
    public AcessoRemotoVOs.Pedido registrar(Long ativoId, Long perfilId, Long userId) {
        AtivoDO a = cmdbAtivoMapper.selectById(ativoId);
        if (a == null) {
            throw exception(ACESSO_REMOTO_INVALIDO, "máquina não encontrada");
        }
        String ip = a.getIp() == null ? "" : a.getIp().trim();
        if (!ComandoAcessoRemoto.enderecoValido(ip)) {
            throw exception(ACESSO_REMOTO_INVALIDO, "a máquina não tem IP no inventário");
        }
        AcessoRemotoPerfilDO perfil = null;
        if (perfilId != null) {
            perfil = perfilMapper.selectById(perfilId);
            if (perfil == null || !Boolean.TRUE.equals(perfil.getAtivo())) {
                throw exception(ACESSO_REMOTO_INVALIDO, "perfil de acesso não encontrado ou desligado");
            }
        }
        String como = perfil == null ? "IP copiado" : perfil.getNome();
        auditoria.registrar("inventario.acesso_remoto", userId, null, Map.of("ativo", a.getNome(), "ip", ip, "perfil", como));
        cmdbHistoricoMapper.insert(HistoricoAtivoDO.builder().ativoId(a.getId()).quando(LocalDateTime.now()).tipo("manual")
                .campo("acesso_remoto").depois("Acesso remoto (" + como + ") para " + ip).userId(userId).build());
        if (perfil == null) {
            return new AcessoRemotoVOs.Pedido(ip, null);
        }
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        Map<String, Object> dados = new HashMap<>();
        dados.put("u", userId);
        dados.put("p", perfil.getId());
        dados.put("ip", ip);
        dados.put("m", a.getNome());
        redis.opsForValue().set(CHAVE_TICKET + hash(ticket), JsonUtils.toJsonString(dados), VALIDADE);
        return new AcessoRemotoVOs.Pedido(ip, ticket);
    }

    /**
     * O lançador troca o ticket pela conexão. O ticket vale uma vez e por 60 segundos; a pessoa precisa continuar ativa,
     * com a permissão e na pasta do cofre do segredo. Sem login: o ticket é a prova.
     */
    @DataPermission(enable = false)
    public AcessoRemotoVOs.Conexao resgatar(String ticket) {
        if (ticket == null || !TICKET.matcher(ticket).matches()) {
            throw exception(ACESSO_REMOTO_INVALIDO, "ticket inválido");
        }
        String json = redis.opsForValue().getAndDelete(CHAVE_TICKET + hash(ticket));
        if (json == null) {
            throw exception(ACESSO_REMOTO_INVALIDO, "ticket vencido ou já usado: clique de novo em Acesso remoto");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> d = JsonUtils.parseObject(json, Map.class);
        Long userId = ((Number) d.get("u")).longValue();
        Long perfilId = ((Number) d.get("p")).longValue();
        String ip = (String) d.get("ip");
        String maquina = (String) d.get("m");
        AdminUserRespDTO u = adminUserApi.getUser(userId);
        if (u == null || !Objects.equals(u.getStatus(), 0) || !permissionApi.hasAnyPermissions(userId, PERMISSAO)) {
            throw exception(ACESSO_REMOTO_INVALIDO, "sem permissão de acesso remoto");
        }
        AcessoRemotoPerfilDO p = perfilMapper.selectById(perfilId);
        if (p == null || !Boolean.TRUE.equals(p.getAtivo())) {
            throw exception(ACESSO_REMOTO_INVALIDO, "perfil de acesso não encontrado ou desligado");
        }
        Programa programa = Programa.de(p.getPrograma())
                .orElseThrow(() -> exception(ACESSO_REMOTO_INVALIDO, "programa desconhecido"));
        boolean usaSenha = programa.aceitaSenha && p.getSegredoId() != null;
        if ((usaSenha || p.getRoteadorSegredoId() != null) && !permissionApi.hasAnyPermissions(userId, "cofre:segredo:usar")) {
            throw exception(ACESSO_REMOTO_INVALIDO, "sem permissão para usar o cofre de senhas");
        }
        // programa que não aceita senha (RealVNC) nem tira a senha do cofre
        CofreService.Credencial c = !usaSenha ? null : cofreService.usarNoAcessoRemoto(p.getSegredoId(), userId, maquina);
        ComandoAcessoRemoto.Roteador roteador = null;
        if (p.getRoteadorEndereco() != null) {
            CofreService.Credencial r = p.getRoteadorSegredoId() == null ? null
                    : cofreService.usarNoAcessoRemoto(p.getRoteadorSegredoId(), userId, maquina);
            roteador = new ComandoAcessoRemoto.Roteador(p.getRoteadorEndereco(), p.getRoteadorPorta() == null ? 8060 : p.getRoteadorPorta(),
                    r == null ? null : r.usuario(), r == null ? null : r.senha());
        }
        ComandoAcessoRemoto.Comando cmd;
        try {
            cmd = ComandoAcessoRemoto.montar(programa, ip, p.getPorta(), c == null ? null : c.usuario(), c == null ? null : c.senha(), roteador);
        } catch (IllegalArgumentException e) {
            throw exception(ACESSO_REMOTO_INVALIDO, e.getMessage());
        }
        auditoria.registrar("inventario.acesso_remoto_aberto", userId, null, Map.of("ativo", maquina == null ? "" : maquina,
                "ip", ip, "perfil", p.getNome()));
        return new AcessoRemotoVOs.Conexao(cmd.programa(), cmd.argumentos(), cmd.rdpUsuario(), cmd.rdpSenha(), cmd.alvo(), maquina);
    }

    static String hash(String ticket) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ticket.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ lançador

    private static final String[] ARQUIVOS_LANCADOR = {"cti-acesso.ps1", "instalar.cmd", "instalar.ps1", "desinstalar.ps1", "LEIA-ME.txt"};
    private static final Pattern SERVIDOR = Pattern.compile("^https?://[A-Za-z0-9.\\-]+(:\\d{1,5})?$");

    /** O lançador em .zip, já apontando para este servidor (o endereço que o técnico usa no navegador). */
    public byte[] lancador(String servidor) throws IOException {
        String s = servidor == null ? "" : servidor.trim().replaceAll("/+$", "");
        if (!SERVIDOR.matcher(s).matches()) {
            throw exception(ACESSO_REMOTO_INVALIDO, "endereço do servidor inválido: " + s);
        }
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(saida, StandardCharsets.UTF_8)) {
            for (String nome : ARQUIVOS_LANCADOR) {
                byte[] conteudo = StreamUtils.copyToByteArray(new ClassPathResource("inventario/lancador/" + nome).getInputStream());
                zip.putNextEntry(new ZipEntry("cti-acesso/" + nome));
                zip.write(conteudo);
                zip.closeEntry();
            }
            Map<String, Object> config = new LinkedHashMap<>();
            config.put("servidor", s);
            Map<String, String> programas = new LinkedHashMap<>();
            programas.put("tightvnc", "tvnviewer.exe");
            programas.put("realvnc", "C:\\Program Files\\RealVNC\\VNC Viewer\\vncviewer.exe");
            programas.put("ultravnc", "C:\\Program Files\\uvnc bvba\\UltraVNC\\vncviewer.exe");
            programas.put("aspia", "aspia_client.exe");
            programas.put("rustdesk", "C:\\Program Files\\RustDesk\\rustdesk.exe");
            programas.put("rdp", "mstsc.exe");
            config.put("programas", programas);
            config.put("ignorarCertificado", false);
            zip.putNextEntry(new ZipEntry("cti-acesso/config.json"));
            zip.write(JsonUtils.toJsonPrettyString(config).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return saida.toByteArray();
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

}
