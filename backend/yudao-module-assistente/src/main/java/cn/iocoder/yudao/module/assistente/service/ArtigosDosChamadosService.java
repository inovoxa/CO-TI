package cn.iocoder.yudao.module.assistente.service;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.atendimento.dominio.PromptsIa;
import cn.iocoder.yudao.module.atendimento.service.IaService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.KbVOs;
import cn.iocoder.yudao.module.itsm.dal.dataobject.KbArtigoChamadoDO;
import cn.iocoder.yudao.module.itsm.dal.mysql.KbArtigoChamadoMapper;
import cn.iocoder.yudao.module.itsm.dominio.HtmlSeguro;
import cn.iocoder.yudao.module.itsm.service.KbService;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.atendimento.enums.ErrorCodeConstants.IA_FALHOU;

/**
 * Base de conhecimento a partir dos chamados resolvidos: acha o problema que se repete (mesma categoria e as mesmas
 * palavras principais no título, em chamados solucionados) e, a pedido, a IA escreve um rascunho de artigo juntando os
 * chamados do grupo. O rascunho não é publicado: a equipe revisa. Antes de ir para a IA, o texto perde e-mails,
 * telefones, IPs e CPFs (o provedor pode ser externo).
 */
@Slf4j
@Service
public class ArtigosDosChamadosService {

    static final int DIAS = 90;
    static final int MINIMO = 3;
    static final int MAXIMO_NO_RASCUNHO = 10;
    static final int LIMITE_TEXTO = 1_500;

    /** Palavras que não dizem qual é o problema */
    static final Set<String> VAZIAS = Set.of("de", "da", "do", "das", "dos", "a", "o", "as", "os", "e", "em", "no", "na", "nos", "nas",
            "para", "pra", "com", "sem", "por", "um", "uma", "que", "se", "meu", "minha", "nao", "esta", "estou", "ser", "sobre",
            "solicito", "solicitacao", "solicitar", "pedido", "preciso", "favor", "ajuda", "problema", "urgente", "erro", "setor",
            "sala", "unidade", "computador", "maquina", "ao", "aos", "ou", "mais", "muito", "ja", "ainda", "esse", "essa", "este");

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern IP = Pattern.compile("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b");
    private static final Pattern CPF = Pattern.compile("\\b\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}\\b");
    private static final Pattern TELEFONE = Pattern.compile("(\\+?55\\s?)?\\(?\\d{2}\\)?\\s?9?\\d{4}[-\\s]?\\d{4}\\b");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private IaService iaService;
    @Resource
    private KbService kbService;
    @Resource
    private KbArtigoChamadoMapper kbArtigoChamadoMapper;

    @Data
    public static class Grupo {
        private String chave;
        /** O título mais comum do grupo */
        private String exemplo;
        private String categoria;
        private int quantidade;
        private LocalDateTime ultimo;
        private List<Long> chamados = new ArrayList<>();
        /** Artigo que já cobre o assunto (criado de um destes chamados, ou com as mesmas palavras no título) */
        private Long artigoId;
        private String artigoTitulo;
    }

    record Chamado(long id, String titulo, String categoria, LocalDateTime solucionado) {
    }

    // ======================================================================================= sugestões

    /** Grupos de chamados solucionados nos últimos 90 dias que se repetem (3 ou mais), os maiores primeiro. */
    @DataPermission(enable = false)
    public List<Grupo> sugestoes() {
        List<Chamado> l = jdbcTemplate.query("""
                SELECT c.id, c.titulo, coalesce(k.nome_completo, '(sem categoria)') AS categoria, c.solucionado_em
                FROM itsm.chamado c LEFT JOIN itsm.categoria k ON k.id = c.categoria_id
                WHERE c.deleted = 0 AND c.status IN (5, 6) AND c.solucionado_em >= ? ORDER BY c.solucionado_em DESC LIMIT 5000
                """, (rs, i) -> new Chamado(rs.getLong("id"), rs.getString("titulo"), rs.getString("categoria"),
                rs.getTimestamp("solucionado_em").toLocalDateTime()), Timestamp.valueOf(LocalDateTime.now().minusDays(DIAS)));
        List<Grupo> grupos = agrupar(l);
        cobertura(grupos);
        return grupos;
    }

    /** Mesma categoria e as duas primeiras palavras que dizem o problema (pelo começo delas, para pegar variações). */
    static List<Grupo> agrupar(List<Chamado> chamados) {
        Map<String, List<Chamado>> porChave = new LinkedHashMap<>();
        for (Chamado c : chamados) {
            String k = chave(c.titulo());
            if (k != null) {
                porChave.computeIfAbsent(c.categoria() + "|" + k, x -> new ArrayList<>()).add(c);
            }
        }
        List<Grupo> res = new ArrayList<>();
        porChave.forEach((k, l) -> {
            if (l.size() < MINIMO) {
                return;
            }
            Grupo g = new Grupo();
            g.setChave(k);
            g.setCategoria(l.get(0).categoria());
            g.setQuantidade(l.size());
            g.setUltimo(l.stream().map(Chamado::solucionado).max(Comparator.naturalOrder()).orElse(null));
            // o título mais repetido; no empate, o primeiro (a lista vem do mais recente para o mais antigo)
            Map<String, Long> contagem = l.stream().collect(Collectors.groupingBy(c -> c.titulo().trim(), LinkedHashMap::new,
                    Collectors.counting()));
            String exemplo = null;
            for (Map.Entry<String, Long> e : contagem.entrySet()) {
                if (exemplo == null || e.getValue() > contagem.get(exemplo)) {
                    exemplo = e.getKey();
                }
            }
            g.setExemplo(exemplo);
            l.stream().limit(50).forEach(c -> g.getChamados().add(c.id()));
            res.add(g);
        });
        res.sort(Comparator.comparingInt(Grupo::getQuantidade).reversed());
        return res.stream().limit(40).collect(Collectors.toCollection(ArrayList::new));
    }

    /** As duas primeiras palavras significativas do título, cortadas em 5 letras ("imprime" e "imprimindo" juntam). */
    static String chave(String titulo) {
        if (titulo == null) {
            return null;
        }
        String s = Normalizer.normalize(titulo, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replace("-", "").replaceAll("[^a-z ]", " ");   // "e-mail" é uma palavra só
        List<String> palavras = new ArrayList<>();
        for (String p : s.split("\\s+")) {
            if (p.length() >= 3 && !VAZIAS.contains(p)) {
                String r = p.length() > 5 ? p.substring(0, 5) : p;
                if (!palavras.contains(r)) {
                    palavras.add(r);
                }
            }
            if (palavras.size() == 2) {
                break;
            }
        }
        return palavras.isEmpty() ? null : String.join(" ", palavras);
    }

    /** Marca o grupo que já tem artigo: criado de um dos chamados, ou um artigo com as mesmas palavras no título. */
    private void cobertura(List<Grupo> grupos) {
        if (grupos.isEmpty()) {
            return;
        }
        Map<Long, Long> artigoDoChamado = new HashMap<>();
        Set<Long> ids = grupos.stream().flatMap(g -> g.getChamados().stream()).collect(Collectors.toSet());
        jdbcTemplate.query("SELECT ac.chamado_id, ac.artigo_id FROM itsm.kb_artigo_chamado ac JOIN itsm.kb_artigo a ON a.id = ac.artigo_id"
                        + " AND a.deleted = 0 WHERE ac.chamado_id = ANY (?)",
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", ids.toArray())),
                (RowCallbackHandler) rs -> artigoDoChamado.put(rs.getLong(1), rs.getLong(2)));
        Map<Long, String> titulos = new HashMap<>();
        Map<String, Long> porChave = new HashMap<>();
        jdbcTemplate.query("SELECT id, titulo FROM itsm.kb_artigo WHERE deleted = 0", (RowCallbackHandler) rs -> {
            titulos.put(rs.getLong(1), rs.getString(2));
            String k = chave(rs.getString(2));
            if (k != null) {
                porChave.putIfAbsent(k, rs.getLong(1));
            }
        });
        for (Grupo g : grupos) {
            Long artigo = g.getChamados().stream().map(artigoDoChamado::get).filter(Objects::nonNull).findFirst()
                    .orElse(porChave.get(g.getChave().substring(g.getChave().indexOf('|') + 1)));
            if (artigo != null) {
                g.setArtigoId(artigo);
                g.setArtigoTitulo(titulos.get(artigo));
            }
        }
    }

    // ======================================================================================= rascunho

    /**
     * Rascunho de artigo escrito pela IA a partir dos chamados (título, descrição e a solução de cada um). Fica como
     * rascunho, ligado aos chamados. @return o id do artigo
     */
    @DataPermission(enable = false)
    @Transactional(rollbackFor = Exception.class)
    public Long gerar(List<Long> chamadoIds, Long userId) {
        List<Long> ids = chamadoIds == null ? List.of() : chamadoIds.stream().filter(Objects::nonNull).distinct().limit(MAXIMO_NO_RASCUNHO).toList();
        if (ids.isEmpty()) {
            throw exception(IA_FALHOU, "escolha os chamados");
        }
        StringBuilder t = new StringBuilder();
        int[] n = {0};
        jdbcTemplate.query("""
                SELECT c.id, c.titulo, c.descricao,
                       (SELECT i.conteudo FROM itsm.interacao i WHERE i.chamado_id = c.id AND i.deleted = 0 AND i.tipo = 'solucao'
                        ORDER BY i.id DESC LIMIT 1) AS solucao
                FROM itsm.chamado c WHERE c.deleted = 0 AND c.id = ANY (?) ORDER BY c.id
                """, ps -> ps.setArray(1, ps.getConnection().createArrayOf("bigint", ids.toArray())), (RowCallbackHandler) rs -> {
            t.append("\n### Chamado ").append(++n[0]).append('\n')
                    .append("Título: ").append(semDadosPessoais(rs.getString("titulo"))).append('\n')
                    .append("Descrição: ").append(cortar(semDadosPessoais(HtmlSeguro.texto(rs.getString("descricao"))))).append('\n')
                    .append("Solução registrada: ").append(cortar(semDadosPessoais(HtmlSeguro.texto(rs.getString("solucao"))))).append('\n');
        });
        if (t.length() == 0) {
            throw exception(IA_FALHOU, "chamados não encontrados");
        }
        String resposta;
        try {
            resposta = iaService.conversar(List.of(PromptsIa.mensagem("system", PROMPT), PromptsIa.mensagem("user", t.toString())),
                    null, "artigo", null, userId).conteudo();
        } catch (IllegalStateException e) {
            throw exception(IA_FALHOU, e.getMessage());
        }
        Rascunho r = ler(resposta);
        KbVOs.ArtigoSalvar s = new KbVOs.ArtigoSalvar();
        s.setTitulo(r.titulo());
        s.setConteudo(r.conteudo() + "<p><em>Rascunho escrito pela IA a partir de " + ids.size()
                + " chamados resolvidos. Revise antes de publicar.</em></p>");
        s.setPublicado(false);
        s.setFaq(false);
        Long id = kbService.salvar(s, userId);
        LocalDateTime agora = LocalDateTime.now();
        ids.forEach(c -> kbArtigoChamadoMapper.insert(KbArtigoChamadoDO.builder().artigoId(id).chamadoId(c).userId(userId).criadoEm(agora).build()));
        return id;
    }

    static final String PROMPT = """
            Você escreve artigos da base de conhecimento da equipe de TI de um órgão público, em português do Brasil.
            Recebe alguns chamados resolvidos sobre o mesmo problema (título, descrição e a solução registrada).
            Escreva UM artigo que sirva para o próximo caso, juntando o que os chamados têm em comum:
            - primeira linha: "TÍTULO: " e um título curto que descreva o problema como o usuário o percebe;
            - depois, em HTML simples (só <h3>, <p>, <ol>, <ul>, <li>, <b>), as seções: Sintomas, Causa provável,
              Solução (passo a passo numerado) e Quando abrir um chamado;
            - não invente passos que não estejam nas soluções; se as soluções forem diferentes, apresente as alternativas;
            - não inclua nomes de pessoas, logins, e-mails, telefones, números de patrimônio, IPs ou números de chamado.
            """;

    record Rascunho(String titulo, String conteudo) {
    }

    /** A resposta da IA: "TÍTULO: ..." na primeira linha e o HTML depois (com ou sem cerca de código). */
    static Rascunho ler(String resposta) {
        String s = resposta == null ? "" : resposta.strip().replaceAll("(?s)^```(?:html)?\\s*", "").replaceAll("(?s)\\s*```$", "");
        String titulo = "Artigo a revisar";
        String corpo = s;
        int fim = s.indexOf('\n');
        String primeira = (fim < 0 ? s : s.substring(0, fim)).strip();
        String sem = primeira.replaceFirst("(?iu)^(?:<[^>]+>)*\\s*t[ií]tulo\\s*:\\s*", "");
        if (!sem.equals(primeira)) {
            titulo = HtmlSeguro.texto(sem).strip();
            corpo = fim < 0 ? "" : s.substring(fim + 1).strip();
        }
        if (titulo.isBlank()) {
            titulo = "Artigo a revisar";
        }
        titulo = titulo.length() > 200 ? titulo.substring(0, 200) : titulo;
        if (!corpo.contains("<")) {
            // veio texto puro: vira parágrafos
            corpo = Arrays.stream(corpo.split("\\n\\s*\\n")).map(p -> "<p>" + HtmlUtils.htmlEscape(p.strip()) + "</p>")
                    .collect(Collectors.joining());
        }
        return new Rascunho(titulo, corpo.isBlank() ? "<p></p>" : corpo);
    }

    /** E-mails, IPs, CPFs e telefones viram marcas: o texto vai para o provedor de IA, que pode ser externo. */
    static String semDadosPessoais(String s) {
        if (s == null) {
            return "";
        }
        String r = EMAIL.matcher(s).replaceAll("[e-mail]");
        r = IP.matcher(r).replaceAll("[IP]");
        r = CPF.matcher(r).replaceAll("[CPF]");
        r = TELEFONE.matcher(r).replaceAll("[telefone]");
        return r;
    }

    private static String cortar(String s) {
        return s.length() > LIMITE_TEXTO ? s.substring(0, LIMITE_TEXTO) + "…" : s;
    }

}
