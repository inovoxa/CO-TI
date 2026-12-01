package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.excel.core.util.Pdf;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.dal.dataobject.ComponenteDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.RedeDispositivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbComponenteMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbRedeDispositivoMapper;
import cn.iocoder.yudao.module.inventario.dominio.FabricanteMac;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.RELATORIO_GRANDE_DEMAIS;

/**
 * Inventário em planilha. Usa a mesma consulta da tela (filtros e escopo de unidade) e registra a exportação na
 * trilha de auditoria.
 */
@Service
public class RelatorioInventarioService {

    static final int LIMITE_LINHAS = 50_000;
    private static final int LOTE = 500;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    static final List<String> COLUNAS = List.of("Nome", "Tipo", "Situação", "Patrimônio", "Número de série", "Fabricante",
            "Modelo", "Sistema", "Versão do sistema", "Sistema sem suporte", "Processador", "Memória (GB)", "Disco (GB)",
            "Disco livre (GB)", "IP", "MAC", "Usuário", "Unidade", "Antivírus", "Origem", "Último inventário", "TAG", "Ramal");

    @Resource
    private AtivoService ativoService;
    @Resource
    private AuditoriaService auditoria;
    @Resource
    private CmdbComponenteMapper cmdbComponenteMapper;
    @Resource
    private CmdbRedeDispositivoMapper cmdbRedeDispositivoMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private DeptApi deptApi;
    @Resource
    private JdbcTemplate jdbcTemplate;

    public List<Planilha.Aba> ativos(AtivoVOs.PaginaReq filtro, Long userId) {
        List<List<Object>> linhas = new ArrayList<>();
        filtro.setPageSize(LOTE);
        int pagina = 1;
        while (true) {
            filtro.setPageNo(pagina++);
            PageResult<AtivoVOs.Resp> p = ativoService.pagina(filtro);
            if (p.getTotal() > LIMITE_LINHAS) {
                throw exception(RELATORIO_GRANDE_DEMAIS, p.getTotal(), LIMITE_LINHAS);
            }
            p.getList().forEach(a -> linhas.add(linha(a)));
            if (p.getList().isEmpty() || linhas.size() >= p.getTotal()) {
                break;
            }
        }
        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("relatorio", "inventario");
        detalhes.put("linhas", linhas.size());
        auditoria.registrar("relatorio.exportado", userId, null, detalhes);
        return List.of(new Planilha.Aba("Ativos", COLUNAS, linhas));
    }

    /** Mais que isto não cabe num PDF que alguém vá ler ou conferir; o Excel aguenta mais */
    static final int LIMITE_PDF = 3_000;
    /** Equipamentos na rede sem cadastro listados no PDF (os vistos mais recentemente) */
    static final int LIMITE_DESCONHECIDOS = 500;

    /**
     * Relatório de equipamentos em PDF, com o filtro da tela (normalmente a unidade): resumo, ativos por tipo, o que está
     * na rede sem cadastro e as assinaturas da conferência.
     */
    public byte[] pdfEquipamentos(AtivoVOs.PaginaReq filtro, Long userId) {
        List<AtivoVOs.Resp> ativos = new ArrayList<>();
        filtro.setPageSize(LOTE);
        int pagina = 1;
        while (true) {
            filtro.setPageNo(pagina++);
            PageResult<AtivoVOs.Resp> p = ativoService.pagina(filtro);
            if (p.getTotal() > LIMITE_PDF) {
                throw exception(RELATORIO_GRANDE_DEMAIS, p.getTotal(), LIMITE_PDF);
            }
            ativos.addAll(p.getList());
            if (p.getList().isEmpty() || ativos.size() >= p.getTotal()) {
                break;
            }
        }
        ativos.sort(Comparator.comparing(AtivoVOs.Resp::getNome, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        // toner mais baixo de cada impressora
        Map<Long, Integer> toner = new HashMap<>();
        List<Long> impressoras = ativos.stream().filter(a -> "impressora".equals(a.getTipo())).map(AtivoVOs.Resp::getId).toList();
        if (!impressoras.isEmpty()) {
            for (ComponenteDO c : cmdbComponenteMapper.selectList(new LambdaQueryWrapperX<ComponenteDO>()
                    .eq(ComponenteDO::getTipo, "suprimento").in(ComponenteDO::getAtivoId, impressoras))) {
                Integer pct = percentual(c.getDados());
                if (pct != null) {
                    toner.merge(c.getAtivoId(), pct, Math::min);
                }
            }
        }

        // título: a unidade do filtro
        Set<Long> depts = null;
        String titulo = "Todas as unidades";
        List<String> descricaoFiltro = new ArrayList<>();
        if (filtro.getDeptId() != null) {
            depts = new HashSet<>(List.of(filtro.getDeptId()));
            List<DeptRespDTO> filhas = deptApi.getChildDeptList(filtro.getDeptId());
            for (DeptRespDTO x : filhas) {
                depts.add(x.getId());
            }
            DeptRespDTO u = deptApi.getDept(filtro.getDeptId());
            titulo = u == null ? "Unidade #" + filtro.getDeptId() : u.getName();
            if (!filhas.isEmpty()) {
                descricaoFiltro.add("inclui as " + filhas.size() + " unidades abaixo dela");
            }
        }

        // o que a descoberta achou na rede da unidade e não está cadastrado
        LambdaQueryWrapperX<RedeDispositivoDO> q = new LambdaQueryWrapperX<>();
        q.isNull(RedeDispositivoDO::getAtivoId).eq(RedeDispositivoDO::getIgnorado, false);
        if (depts != null) {
            q.in(RedeDispositivoDO::getDeptId, depts);
        }
        long totalDesconhecidos = cmdbRedeDispositivoMapper.selectCount(q);
        q.orderByDesc(RedeDispositivoDO::getUltimaVez).last("LIMIT " + LIMITE_DESCONHECIDOS);
        List<RelatorioUnidadeHtml.Desconhecido> desconhecidos = cmdbRedeDispositivoMapper.selectList(q).stream()
                .sorted(Comparator.comparing(d -> ipOrdenavel(d.getIp())))
                .map(d -> {
                    FabricanteMac.Info f = FabricanteMac.de(d.getMac());
                    return new RelatorioUnidadeHtml.Desconhecido(d.getIp(), d.getMac(), f == null ? null : f.fabricante(), d.getNome(),
                            d.getUltimaVez());
                }).toList();

        if (filtro.getTipo() != null && !filtro.getTipo().isBlank()) {
            descricaoFiltro.add("Tipo: " + filtro.getTipo());
        }
        if (filtro.getSituacao() != null && !filtro.getSituacao().isBlank()) {
            descricaoFiltro.add("Situação: " + filtro.getSituacao());
        }
        if (filtro.getBusca() != null && !filtro.getBusca().isBlank()) {
            descricaoFiltro.add("Busca: " + filtro.getBusca().trim());
        }
        if (filtro.getAlerta() != null && !filtro.getAlerta().isBlank()) {
            descricaoFiltro.add("Só com alerta: " + filtro.getAlerta());
        }
        AdminUserDO quem = userId == null ? null : adminUserMapper.selectById(userId);

        byte[] pdf = Pdf.gerar(RelatorioUnidadeHtml.montar(new RelatorioUnidadeHtml.Dados(cabecalho(), titulo, descricaoFiltro,
                quem == null ? null : quem.getNickname(), LocalDateTime.now(), ativos, toner, desconhecidos, (int) totalDesconhecidos)));
        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("relatorio", "equipamentos_pdf");
        detalhes.put("unidade", titulo);
        detalhes.put("linhas", ativos.size());
        auditoria.registrar("relatorio.exportado", userId, null, detalhes);
        return pdf;
    }

    /** O mesmo cabeçalho dos outros relatórios em PDF (Logs › cabeçalho do relatório); null se não foi preenchido. */
    private RelatorioUnidadeHtml.Cabecalho cabecalho() {
        try {
            List<RelatorioUnidadeHtml.Cabecalho> l = jdbcTemplate.query(
                    "SELECT orgao, setor, endereco, logo, logo_tipo FROM logs.relatorio_cabecalho WHERE id = 1", (rs, i) -> {
                        byte[] logo = rs.getBytes(4);
                        return new RelatorioUnidadeHtml.Cabecalho(rs.getString(1), rs.getString(2), rs.getString(3),
                                logo == null ? null : "data:" + rs.getString(5) + ";base64," + Base64.getEncoder().encodeToString(logo));
                    });
            return l.isEmpty() ? null : l.get(0);
        } catch (DataAccessException e) {
            return null;
        }
    }

    private static Integer percentual(String dados) {
        try {
            Object v = JsonUtils.parseObject(dados, Map.class).get("percentual");
            return v == null ? null : Integer.valueOf(v.toString());
        } catch (Exception e) {
            return null;
        }
    }

    /** IPv4 em ordem numérica (10.0.0.9 antes de 10.0.0.10) */
    static String ipOrdenavel(String ip) {
        if (ip == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (String p : ip.split("\\.")) {
            b.append(String.format("%3s", p).replace(' ', '0')).append('.');
        }
        return b.toString();
    }

    static List<Object> linha(AtivoVOs.Resp a) {
        return Arrays.asList(a.getNome(), a.getTipo(), a.getSituacao(), a.getPatrimonio(), a.getNumeroSerie(), a.getFabricante(),
                a.getModelo(), a.getSoNome(), a.getSoVersao(), Boolean.TRUE.equals(a.getSoSemSuporte()) ? "Sim" : "Não",
                a.getCpu(), gb(a.getMemoriaMb()), gb(a.getDiscoTotalMb()), gb(a.getDiscoLivreMb()), a.getIp(), a.getMac(),
                a.getUsuarioNome() != null ? a.getUsuarioNome() : a.getUsuarioLogin(), a.getDeptNome(), a.getAntivirus(),
                a.getOrigem(), dataHora(a.getUltimoInventario()), a.getTag(), a.getRamal());
    }

    private static Double gb(Number mb) {
        return mb == null ? null : Math.round(mb.doubleValue() / 102.4) / 10.0;
    }

    private static String dataHora(LocalDateTime d) {
        return d == null ? null : DATA_HORA.format(d);
    }

}
