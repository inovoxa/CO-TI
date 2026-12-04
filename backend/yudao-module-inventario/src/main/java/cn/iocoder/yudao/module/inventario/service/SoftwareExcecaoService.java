package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.identidade.service.AuditoriaService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.SoftwareDesatualizadoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.SoftwareExcecaoDO;
import cn.iocoder.yudao.module.inventario.dal.dataobject.SoftwareRegraDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbSoftwareExcecaoMapper;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbSoftwareRegraMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.inventario.enums.ErrorCodeConstants.REGRA_SOFTWARE_INVALIDA;

/**
 * Exceções com prazo nas regras de software (sistema legado que precisa do Java 7, TeamViewer do fornecedor...). Enquanto
 * valem, o problema aparece como aceito e não abre alerta; vencidas, o problema volta sozinho e a exceção fica na lista
 * para revisão.
 */
@Service
public class SoftwareExcecaoService {

    /** Exceção não vale para sempre: revisão pelo menos a cada dois anos */
    static final int MAXIMO_ANOS = 2;

    @Resource
    private CmdbSoftwareExcecaoMapper cmdbSoftwareExcecaoMapper;
    @Resource
    private CmdbSoftwareRegraMapper cmdbSoftwareRegraMapper;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private AuditoriaService auditoriaService;

    /** Todas, as vigentes primeiro (vencendo antes no topo), depois as vencidas. */
    public List<SoftwareDesatualizadoVOs.Excecao> listar() {
        List<SoftwareExcecaoDO> l = cmdbSoftwareExcecaoMapper.selectList(new LambdaQueryWrapperX<SoftwareExcecaoDO>()
                .orderByAsc(SoftwareExcecaoDO::getValidoAte));
        if (l.isEmpty()) {
            return List.of();
        }
        Map<Long, String> regras = cmdbSoftwareRegraMapper.selectByIds(l.stream().map(SoftwareExcecaoDO::getRegraId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(SoftwareRegraDO::getId, SoftwareRegraDO::getNome));
        Set<Long> idsAtivos = l.stream().map(SoftwareExcecaoDO::getAtivoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> ativos = idsAtivos.isEmpty() ? Map.of() : cmdbAtivoMapper.selectByIds(idsAtivos).stream()
                .collect(Collectors.toMap(AtivoDO::getId, AtivoDO::getNome));
        Map<Long, String> nomesDept = unidadeRedeService.nomesDept();
        LocalDate hoje = LocalDate.now();
        List<SoftwareDesatualizadoVOs.Excecao> r = new ArrayList<>();
        for (SoftwareExcecaoDO e : l) {
            SoftwareDesatualizadoVOs.Excecao vo = new SoftwareDesatualizadoVOs.Excecao();
            vo.setId(e.getId());
            vo.setRegraId(e.getRegraId());
            vo.setRegra(regras.getOrDefault(e.getRegraId(), "#" + e.getRegraId()));
            vo.setAtivoId(e.getAtivoId());
            vo.setAtivo(e.getAtivoId() == null ? null : ativos.getOrDefault(e.getAtivoId(), "#" + e.getAtivoId()));
            vo.setDeptId(e.getDeptId());
            vo.setUnidade(e.getDeptId() == null ? null : nomesDept.getOrDefault(e.getDeptId(), "#" + e.getDeptId()));
            vo.setMotivo(e.getMotivo());
            vo.setResponsavel(e.getResponsavel());
            vo.setValidoAte(e.getValidoAte());
            vo.setVigente(!e.getValidoAte().isBefore(hoje));
            vo.setCriadoEm(e.getCreateTime());
            r.add(vo);
        }
        r.sort(Comparator.comparing((SoftwareDesatualizadoVOs.Excecao x) -> !x.isVigente()));
        return r;
    }

    public Long salvar(SoftwareDesatualizadoVOs.Excecao req, Long userId) {
        if (cmdbSoftwareRegraMapper.selectById(req.getRegraId()) == null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "regra não encontrada");
        }
        if ((req.getAtivoId() == null) == (req.getDeptId() == null)) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "escolha um computador ou uma unidade");
        }
        if (req.getAtivoId() != null && cmdbAtivoMapper.selectById(req.getAtivoId()) == null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "computador não encontrado");
        }
        LocalDate hoje = LocalDate.now();
        if (req.getValidoAte().isBefore(hoje)) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "a data de validade já passou");
        }
        if (req.getValidoAte().isAfter(hoje.plusYears(MAXIMO_ANOS))) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "a exceção vale no máximo " + MAXIMO_ANOS + " anos; renove quando vencer");
        }
        SoftwareExcecaoDO e = SoftwareExcecaoDO.builder().id(req.getId()).regraId(req.getRegraId()).ativoId(req.getAtivoId())
                .deptId(req.getDeptId()).motivo(req.getMotivo().strip()).responsavel(req.getResponsavel().strip())
                .validoAte(req.getValidoAte()).build();
        if (req.getId() == null) {
            cmdbSoftwareExcecaoMapper.insert(e);
        } else {
            if (cmdbSoftwareExcecaoMapper.selectById(req.getId()) == null) {
                throw exception(REGRA_SOFTWARE_INVALIDA, "exceção não encontrada");
            }
            cmdbSoftwareExcecaoMapper.updateById(e);
            // computador ↔ unidade: o campo que ficou vazio também vai para o banco
            cmdbSoftwareExcecaoMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SoftwareExcecaoDO>()
                    .eq(SoftwareExcecaoDO::getId, e.getId()).set(SoftwareExcecaoDO::getAtivoId, e.getAtivoId())
                    .set(SoftwareExcecaoDO::getDeptId, e.getDeptId()));
        }
        auditoriaService.registrar("inventario.excecao_software", userId, null, Map.of("excecao", e.getId(), "regra", e.getRegraId(),
                "ate", e.getValidoAte().toString(), "motivo", e.getMotivo()));
        return e.getId();
    }

    public void excluir(Long id, Long userId) {
        SoftwareExcecaoDO e = cmdbSoftwareExcecaoMapper.selectById(id);
        if (e == null) {
            throw exception(REGRA_SOFTWARE_INVALIDA, "exceção não encontrada");
        }
        cmdbSoftwareExcecaoMapper.deleteById(id);
        auditoriaService.registrar("inventario.excecao_software_excluida", userId, null, Map.of("excecao", id, "regra", e.getRegraId()));
    }

    public List<Planilha.Aba> planilha() {
        List<List<Object>> linhas = listar().stream().<List<Object>>map(e -> Arrays.asList(e.getRegra(),
                e.getAtivo() != null ? e.getAtivo() : "Unidade: " + e.getUnidade(), e.getMotivo(), e.getResponsavel(), e.getValidoAte(),
                e.isVigente() ? "Vigente" : "Vencida", e.getCriadoEm())).toList();
        return List.of(new Planilha.Aba("Exceções", List.of("Regra", "Vale para", "Motivo", "Responsável", "Válida até", "Situação",
                "Criada em"), linhas));
    }

}
