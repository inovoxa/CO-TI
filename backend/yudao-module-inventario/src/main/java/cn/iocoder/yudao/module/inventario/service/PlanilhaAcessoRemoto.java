package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.excel.core.util.Planilha;
import cn.iocoder.yudao.module.cofre.service.CofreService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AcessoRemotoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AcessoRemotoPerfilDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.AcessoRemotoPerfilMapper;
import cn.iocoder.yudao.module.inventario.dominio.ComandoAcessoRemoto.Programa;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.PlanilhaVOs;
import cn.iocoder.yudao.module.itsm.service.planilha.ImportacaoCadastro;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Planilha dos perfis de acesso remoto. Sem senha nenhuma: o segredo do cofre vai pelo nome e, na importação, precisa
 * existir no cofre com esse nome.
 */
@Service
public class PlanilhaAcessoRemoto extends ImportacaoCadastro<AcessoRemotoPerfilDO, AcessoRemotoVOs.PerfilSalvar> {

    private static final String NOME = "nome", PROGRAMA = "programa", PORTA = "porta", SEGREDO = "segredo", ROTEADOR = "roteador",
            ROTEADOR_PORTA = "roteadorporta", ROTEADOR_SEGREDO = "roteadorsegredo", FAIXAS = "faixas", ORDEM = "ordem", ATIVO = "ativo";
    static final List<String> COLUNAS = List.of("Perfil", "Programa", "Porta", "Senha no cofre", "Roteador do Aspia",
            "Porta do roteador", "Senha do roteador no cofre", "Faixas de IP", "Ordem", "Situação");

    @Resource
    private AcessoRemotoService acessoRemotoService;
    @Resource
    private AcessoRemotoPerfilMapper perfilMapper;
    @Resource
    private CofreService cofreService;

    public List<Planilha.Aba> planilha() {
        List<List<Object>> linhas = new ArrayList<>();
        for (AcessoRemotoVOs.Perfil p : acessoRemotoService.listar(false)) {
            linhas.add(new ArrayList<>(Arrays.asList(p.getNome(), p.getProgramaRotulo(), p.getPorta() == null ? "" : p.getPorta(),
                    nn(p.getSegredoNome()), nn(p.getRoteadorEndereco()), p.getRoteadorPorta() == null ? "" : p.getRoteadorPorta(),
                    nn(p.getRoteadorSegredoNome()), p.getFaixas() == null ? "" : p.getFaixas().replace("\n", ", "),
                    p.getOrdem() == null ? 0 : p.getOrdem(), ativa(p.getAtivo()))));
        }
        return List.of(new Planilha.Aba("Acesso remoto", COLUNAS, linhas));
    }

    @Override
    protected String recurso() {
        return "acesso_remoto";
    }

    @Override
    protected Map<String, String> titulos() {
        Map<String, String> m = new HashMap<>();
        m.put("perfil", NOME);
        m.put("nome", NOME);
        m.put("programa", PROGRAMA);
        m.put("porta", PORTA);
        m.put("senhanocofre", SEGREDO);
        m.put("segredo", SEGREDO);
        m.put("roteadordoaspia", ROTEADOR);
        m.put("roteador", ROTEADOR);
        m.put("portadoroteador", ROTEADOR_PORTA);
        m.put("senhadoroteadornocofre", ROTEADOR_SEGREDO);
        m.put("faixasdeip", FAIXAS);
        m.put("faixas", FAIXAS);
        m.put("ordem", ORDEM);
        m.put("situacao", ATIVO);
        return m;
    }

    @Override
    protected String campoNome() {
        return NOME;
    }

    @Override
    protected String colunaNome() {
        return "Perfil";
    }

    @Override
    protected List<AcessoRemotoPerfilDO> existentes() {
        return acessoRemotoService.todos();
    }

    @Override
    protected Long id(AcessoRemotoPerfilDO e) {
        return e.getId();
    }

    @Override
    protected String nome(AcessoRemotoPerfilDO e) {
        return e.getNome();
    }

    @Override
    protected boolean retiravel(AcessoRemotoPerfilDO e) {
        return Boolean.TRUE.equals(e.getAtivo());
    }

    @Override
    protected AcessoRemotoVOs.PerfilSalvar montar(Map<String, String> c, AcessoRemotoPerfilDO atual, Set<String> novosAntes) {
        AcessoRemotoVOs.PerfilSalvar v = new AcessoRemotoVOs.PerfilSalvar();
        v.setId(atual == null ? null : atual.getId());
        v.setNome(atual == null ? vazio(c.get(NOME)) : atual.getNome());
        String prog = texto(c, PROGRAMA, atual == null ? null : atual.getPrograma());
        Programa programa = Programa.de(prog).orElseThrow(() -> new IllegalArgumentException(
                "programa desconhecido: " + prog + " (use TightVNC, UltraVNC, Aspia, RustDesk ou RDP)"));
        v.setPrograma(programa.chave);
        v.setPorta(inteiro(c, PORTA, atual == null ? null : atual.getPorta(), "Porta"));
        v.setSegredoId(segredo(c, SEGREDO, atual == null ? null : atual.getSegredoId()));
        v.setRoteadorEndereco(texto(c, ROTEADOR, atual == null ? null : atual.getRoteadorEndereco()));
        v.setRoteadorPorta(inteiro(c, ROTEADOR_PORTA, atual == null ? null : atual.getRoteadorPorta(), "Porta do roteador"));
        v.setRoteadorSegredoId(segredo(c, ROTEADOR_SEGREDO, atual == null ? null : atual.getRoteadorSegredoId()));
        String faixas = c.containsKey(FAIXAS) ? c.get(FAIXAS) : (atual == null ? null : atual.getFaixas());
        try {
            v.setFaixas(AcessoRemotoService.normalizarFaixas(faixas));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
        v.setOrdem(inteiro(c, ORDEM, atual == null ? null : atual.getOrdem(), "Ordem"));
        v.setAtivo(situacao(c, ATIVO, atual == null ? null : atual.getAtivo()));
        return v;
    }

    /** Segredo pelo nome: precisa existir e ser um só. Coluna ausente mantém o atual; vazia tira. */
    private Long segredo(Map<String, String> c, String campo, Long atual) {
        if (!c.containsKey(campo)) {
            return atual;
        }
        String nome = vazio(c.get(campo));
        if (nome == null) {
            return null;
        }
        List<Long> ids = cofreService.idsPorNome(nome);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("não há senha \"" + nome + "\" no cofre: cadastre lá antes");
        }
        if (ids.size() > 1) {
            throw new IllegalArgumentException("há mais de uma senha \"" + nome + "\" no cofre: dê nomes diferentes");
        }
        return ids.get(0);
    }

    @Override
    protected List<PlanilhaVOs.Mudanca> mudancas(AcessoRemotoPerfilDO atual, AcessoRemotoVOs.PerfilSalvar novo) {
        List<PlanilhaVOs.Mudanca> m = new ArrayList<>();
        boolean n = atual == null;
        Map<Long, String> nomes = cofreService.nomes(Arrays.asList(novo.getSegredoId(), novo.getRoteadorSegredoId(),
                n ? null : atual.getSegredoId(), n ? null : atual.getRoteadorSegredoId()));
        comparar(m, "Programa", n ? null : rotulo(atual.getPrograma()), rotulo(novo.getPrograma()));
        comparar(m, "Porta", n ? null : atual.getPorta(), novo.getPorta());
        comparar(m, "Senha no cofre", n ? null : nomes.get(atual.getSegredoId()), nomes.get(novo.getSegredoId()));
        comparar(m, "Roteador do Aspia", n ? null : atual.getRoteadorEndereco(), novo.getRoteadorEndereco());
        comparar(m, "Porta do roteador", n ? null : atual.getRoteadorPorta(), novo.getRoteadorPorta());
        comparar(m, "Senha do roteador no cofre", n ? null : nomes.get(atual.getRoteadorSegredoId()), nomes.get(novo.getRoteadorSegredoId()));
        comparar(m, "Faixas de IP", n ? null : atual.getFaixas(), novo.getFaixas());
        comparar(m, "Ordem", n ? null : atual.getOrdem(), novo.getOrdem());
        comparar(m, "Situação", n ? null : ativa(atual.getAtivo()), ativa(novo.getAtivo()));
        return m;
    }

    @Override
    protected void gravar(AcessoRemotoVOs.PerfilSalvar novo) {
        acessoRemotoService.salvar(novo);
    }

    @Override
    protected void retirar(AcessoRemotoPerfilDO e) {
        perfilMapper.updateById(AcessoRemotoPerfilDO.builder().id(e.getId()).ativo(false).build());
    }

    private static String rotulo(String chave) {
        return chave == null ? null : Programa.de(chave).map(p -> p.rotulo).orElse(chave);
    }

    private static String nn(String s) {
        return s == null ? "" : s;
    }

}
