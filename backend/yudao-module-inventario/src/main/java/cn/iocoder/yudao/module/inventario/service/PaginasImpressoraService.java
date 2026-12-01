package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SnmpVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbLeituraPaginasMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbLeituraPaginasMapper.Leitura;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/**
 * Páginas impressas por mês, a partir das leituras diárias do contador (SNMP). O mês vale a última leitura dele menos a
 * última leitura antes dele (ou a primeira dele, para a impressora que começou a ser lida no meio do mês).
 */
@Service
public class PaginasImpressoraService {

    /** Mais que isto fica pesado de ver e não ajuda a comparar */
    static final int MAXIMO_MESES = 24;

    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private CmdbLeituraPaginasMapper cmdbLeituraPaginasMapper;
    @Resource
    private DeptApi deptApi;

    public SnmpVOs.Paginas paginas(SnmpVOs.PaginasReq req) {
        YearMonth ate = req.getAte() == null ? YearMonth.now() : YearMonth.parse(req.getAte());
        YearMonth de = req.getDe() == null ? ate.minusMonths(5) : YearMonth.parse(req.getDe());
        if (de.isAfter(ate)) {
            throw invalidParamException("O mês inicial vem depois do final");
        }
        if (de.plusMonths(MAXIMO_MESES - 1).isBefore(ate)) {
            throw invalidParamException("No máximo " + MAXIMO_MESES + " meses por vez");
        }
        List<YearMonth> meses = new ArrayList<>();
        for (YearMonth m = de; !m.isAfter(ate); m = m.plusMonths(1)) {
            meses.add(m);
        }

        LambdaQueryWrapperX<AtivoDO> q = new LambdaQueryWrapperX<AtivoDO>().eqIfPresent(AtivoDO::getId, req.getAtivoId());
        q.eq(AtivoDO::getTipo, "impressora").ne(AtivoDO::getSituacao, "baixado");
        if (req.getDeptId() != null) {
            Set<Long> depts = new HashSet<>(List.of(req.getDeptId()));
            deptApi.getChildDeptList(req.getDeptId()).forEach(d -> depts.add(d.getId()));
            q.in(AtivoDO::getDeptId, depts);
        }
        List<AtivoDO> impressoras = cmdbAtivoMapper.selectList(q);
        Map<Long, List<Leitura>> porAtivo = impressoras.isEmpty() ? Map.of()
                : cmdbLeituraPaginasMapper.listar(impressoras.stream().map(AtivoDO::getId).toList(), ate.atEndOfMonth()).stream()
                .collect(Collectors.groupingBy(Leitura::ativoId));
        Map<Long, String> unidades = new HashMap<>();

        List<SnmpVOs.PaginasLinha> linhas = new ArrayList<>();
        for (AtivoDO a : impressoras) {
            List<Leitura> l = porAtivo.getOrDefault(a.getId(), List.of());
            SnmpVOs.PaginasLinha linha = new SnmpVOs.PaginasLinha();
            linha.setAtivoId(a.getId());
            linha.setNome(a.getNome());
            linha.setFabricante(a.getFabricante());
            linha.setModelo(a.getModelo());
            linha.setNumeroSerie(a.getNumeroSerie());
            linha.setIp(a.getIp());
            linha.setUnidade(a.getDeptId() == null ? null : unidades.computeIfAbsent(a.getDeptId(), id -> {
                DeptRespDTO d = deptApi.getDept(id);
                return d == null ? "#" + id : d.getName();
            }));
            if (!l.isEmpty()) {
                linha.setContador(l.get(l.size() - 1).paginas());
                linha.setUltimaLeitura(l.get(l.size() - 1).dia());
            }
            Map<String, Long> porMes = new LinkedHashMap<>();
            long total = 0;
            boolean algum = false;
            for (YearMonth m : meses) {
                Long p = doMes(l, m);
                porMes.put(m.toString(), p);
                if (p != null) {
                    total += p;
                    algum = true;
                }
            }
            linha.setMeses(porMes);
            linha.setTotal(algum ? total : null);
            linhas.add(linha);
        }
        linhas.sort(Comparator.comparing((SnmpVOs.PaginasLinha x) -> x.getTotal() == null ? -1 : x.getTotal()).reversed()
                .thenComparing(SnmpVOs.PaginasLinha::getNome, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        SnmpVOs.Paginas res = new SnmpVOs.Paginas();
        res.setMeses(meses.stream().map(YearMonth::toString).toList());
        res.setLinhas(linhas);
        return res;
    }

    /**
     * Páginas no mês: última leitura do mês menos a última antes dele (sem ela, a primeira do mês). Null quando não houve
     * leitura no mês, quando só há uma leitura (não dá para medir) ou quando o contador voltou (placa trocada, reset).
     *
     * @param leituras em ordem de dia
     */
    static Long doMes(List<Leitura> leituras, YearMonth mes) {
        LocalDate inicio = mes.atDay(1), fim = mes.atEndOfMonth();
        Leitura antes = null, primeira = null, ultima = null;
        for (Leitura x : leituras) {
            if (x.dia().isBefore(inicio)) {
                antes = x;
            } else if (!x.dia().isAfter(fim)) {
                if (primeira == null) {
                    primeira = x;
                }
                ultima = x;
            }
        }
        if (ultima == null) {
            return null;
        }
        Leitura base = antes != null ? antes : primeira;
        if (base == ultima) {
            return null;
        }
        long p = ultima.paginas() - base.paginas();
        return p < 0 ? null : p;
    }

    /** Planilha com o mesmo filtro da tela. */
    public List<Planilha.Aba> planilha(SnmpVOs.PaginasReq req) {
        SnmpVOs.Paginas p = paginas(req);
        List<String> cab = new ArrayList<>(List.of("Impressora", "Fabricante", "Modelo", "Nº de série", "Unidade", "IP"));
        cab.addAll(p.getMeses());
        cab.addAll(List.of("Total", "Contador atual", "Última leitura"));
        List<List<Object>> linhas = new ArrayList<>();
        for (SnmpVOs.PaginasLinha l : p.getLinhas()) {
            List<Object> r = new ArrayList<>(Arrays.asList(l.getNome(), l.getFabricante(), l.getModelo(), l.getNumeroSerie(),
                    l.getUnidade(), l.getIp()));
            p.getMeses().forEach(m -> r.add(l.getMeses().get(m)));
            r.add(l.getTotal());
            r.add(l.getContador());
            r.add(l.getUltimaLeitura() == null ? null : l.getUltimaLeitura().toString());
            linhas.add(r);
        }
        return List.of(new Planilha.Aba("Páginas por mês", cab, linhas));
    }

}
