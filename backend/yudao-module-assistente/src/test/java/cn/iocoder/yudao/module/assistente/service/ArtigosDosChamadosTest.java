package cn.iocoder.yudao.module.assistente.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Agrupamento dos chamados que se repetem, leitura da resposta da IA e a limpeza de dados pessoais. */
class ArtigosDosChamadosTest {

    private static ArtigosDosChamadosService.Chamado c(long id, String titulo, String categoria) {
        return new ArtigosDosChamadosService.Chamado(id, titulo, categoria, LocalDateTime.of(2026, 11, 1, 10, 0).plusDays(id));
    }

    @Test
    void variacoesDoMesmoProblemaJuntam() {
        assertEquals(ArtigosDosChamadosService.chave("Impressora não imprime"),
                ArtigosDosChamadosService.chave("impressora nao esta imprimindo!!"));
        assertEquals(ArtigosDosChamadosService.chave("Senha do e-mail bloqueada"),
                ArtigosDosChamadosService.chave("SENHA EMAIL bloqueou"));
        assertNotEquals(ArtigosDosChamadosService.chave("Impressora não imprime"), ArtigosDosChamadosService.chave("Senha bloqueada"));
        assertNull(ArtigosDosChamadosService.chave("urgente!!! 123"));
    }

    @Test
    void soGruposComTresOuMaisNaMesmaCategoria() {
        List<ArtigosDosChamadosService.Grupo> g = ArtigosDosChamadosService.agrupar(List.of(
                c(1, "Impressora não imprime", "Impressão"), c(2, "Impressora nao imprime", "Impressão"),
                c(3, "impressora não está imprimindo", "Impressão"), c(4, "Impressora não imprime", "Rede"),
                c(5, "Senha bloqueada", "Acesso"), c(6, "Senha bloqueada", "Acesso")));
        assertEquals(1, g.size());
        assertEquals(3, g.get(0).getQuantidade());
        assertEquals("Impressão", g.get(0).getCategoria());
        assertEquals(List.of(1L, 2L, 3L), g.get(0).getChamados());
        assertEquals("Impressora não imprime", g.get(0).getExemplo());
    }

    @Test
    void leTituloECorpoDaResposta() {
        ArtigosDosChamadosService.Rascunho r = ArtigosDosChamadosService.ler(
                "```html\nTÍTULO: Impressora parou de imprimir\n<h3>Sintomas</h3><p>Nada sai.</p>\n```");
        assertEquals("Impressora parou de imprimir", r.titulo());
        assertTrue(r.conteudo().startsWith("<h3>Sintomas</h3>"), r.conteudo());
        // sem a linha de título e em texto puro: título padrão e parágrafos
        ArtigosDosChamadosService.Rascunho s = ArtigosDosChamadosService.ler("Reinicie o spooler.\n\nTeste de novo.");
        assertEquals("Artigo a revisar", s.titulo());
        assertEquals("<p>Reinicie o spooler.</p><p>Teste de novo.</p>", s.conteudo());
    }

    @Test
    void dadosPessoaisNaoVaoParaAIa() {
        String t = ArtigosDosChamadosService.semDadosPessoais(
                "Fulano (fulano.tal@prefeitura.sp.gov.br, (16) 99123-4567, CPF 123.456.789-09) no IP 10.0.15.23");
        assertFalse(t.contains("@"), t);
        assertFalse(t.contains("99123"), t);
        assertFalse(t.contains("123.456.789"), t);
        assertFalse(t.contains("10.0.15.23"), t);
        assertTrue(t.contains("[e-mail]") && t.contains("[telefone]") && t.contains("[CPF]") && t.contains("[IP]"), t);
    }
}
