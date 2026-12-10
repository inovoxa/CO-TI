package cn.iocoder.yudao.module.system.service.monitor;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.system.dal.dataobject.monitor.MonitorUnitDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.dal.mysql.monitor.MonitorUnitMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Unidade (Monitoramento → Unidades e endereços) de cada setor: a do próprio setor, se ele for uma unidade; num
 * subsetor, a do primeiro setor acima que é unidade. É a mesma regra dos telefones e do inventário. A unidade é
 * identificada pelo departamento a que está ligada, e o nome vem sempre do cadastro de unidades.
 */
@Service
public class UnidadeDoSetorService {

    @Resource
    private MonitorUnitMapper unitMapper;
    @Resource
    private DeptMapper deptMapper;

    /** Unidades e endereços pelo próprio cadastro: id da unidade → nome (ativas primeiro, depois pelo nome). */
    @DataPermission(enable = false)
    public Map<Long, String> porId() {
        Map<Long, String> m = new LinkedHashMap<>();
        unitMapper.selectList().stream()
                .sorted(Comparator.comparing(MonitorUnitDO::getStatus, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(MonitorUnitDO::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .forEach(u -> m.put(u.getId(), u.getName()));
        return m;
    }

    /** Todas as unidades: departamento da unidade → nome; havendo mais de uma no setor, a ativa e depois pelo nome. */
    @DataPermission(enable = false)
    public Map<Long, String> unidades() {
        Map<Long, String> m = new LinkedHashMap<>();
        unitMapper.selectList().stream()
                .sorted(Comparator.comparing(MonitorUnitDO::getStatus, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(MonitorUnitDO::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .forEach(u -> m.putIfAbsent(u.getDeptId(), u.getName()));
        return m;
    }

    /** Setor → nome da unidade que o contém. Fica de fora o setor que não está dentro de nenhuma unidade. */
    @DataPermission(enable = false)
    public Map<Long, String> nomeDaUnidade(Collection<Long> setores) {
        Map<Long, String> nomes = unidades();
        Map<Long, String> r = new HashMap<>();
        unidadeDe(setores, nomes.keySet()).forEach((s, u) -> r.put(s, nomes.get(u)));
        return r;
    }

    /** Setor → departamento da unidade que o contém (a chave de {@link #unidades()}). */
    @DataPermission(enable = false)
    public Map<Long, Long> unidadeDe(Collection<Long> setores) {
        return unidadeDe(setores, unidades().keySet());
    }

    private Map<Long, Long> unidadeDe(Collection<Long> setores, Set<Long> unidades) {
        Map<Long, Long> r = new HashMap<>();
        if (setores.stream().noneMatch(Objects::nonNull) || unidades.isEmpty()) {
            return r;
        }
        Map<Long, Long> pai = new HashMap<>();
        deptMapper.selectList().forEach(d -> pai.put(d.getId(), d.getParentId()));
        for (Long s : setores) {
            Long atual = s;
            // o limite só protege de uma árvore com ciclo
            for (int i = 0; atual != null && i < 50; i++) {
                if (unidades.contains(atual)) {
                    r.put(s, atual);
                    break;
                }
                atual = pai.get(atual);
            }
        }
        return r;
    }

}
