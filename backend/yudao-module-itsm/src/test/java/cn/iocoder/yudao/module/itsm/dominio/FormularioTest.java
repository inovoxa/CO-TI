package cn.iocoder.yudao.module.itsm.dominio;

import cn.iocoder.yudao.module.itsm.dominio.Formulario.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FormularioTest {

    private static final Definicao CONDICIONAL = new Definicao(List.of(new Secao("s", List.of(
            new Pergunta("sistemas", "Sistemas", "multipla", true, List.of("A", "B", "C"), null),
            new Pergunta("detalhe_a", "Detalhe de A", "text", true, null, null, null,
                    List.of(new Condicao("sistemas", List.of("A")))),
            new Pergunta("colega", "Tem colega?", "radios", false, List.of("Sim", "Não"), null, null,
                    List.of(new Condicao("sistemas", List.of("B")))),
            new Pergunta("login", "Login", "text", true, null, null, null,
                    List.of(new Condicao("colega", List.of("Sim"))))))));

    @Test
    void perguntaOcultaNaoEObrigatoriaEARespostaEDescartada() {
        Resultado r = Formulario.validar(CONDICIONAL, Map.of("sistemas", List.of("C"), "detalhe_a", "enviado à força"));
        assertTrue(r.valido());
        assertEquals(Map.of("sistemas", "C"), r.respostas());
    }

    @Test
    void perguntaVisivelContinuaObrigatoria() {
        assertEquals(Set.of("detalhe_a"), Formulario.validar(CONDICIONAL, Map.of("sistemas", List.of("A", "C"))).erros().keySet());
    }

    @Test
    void ocultarAPerguntaDeOrigemOcultaAsQueDependemDela() {
        Resultado r = Formulario.validar(CONDICIONAL, Map.of("sistemas", List.of("C"), "colega", "Sim"));
        assertTrue(r.valido());
        assertFalse(r.respostas().containsKey("colega"));
    }

    @Test
    void multiplaGravaSeparadoERecusaOpcaoForaDaLista() {
        assertEquals("A; B", Formulario.validar(CONDICIONAL, Map.of("sistemas", List.of("A", "B"), "detalhe_a", "x"))
                .respostas().get("sistemas"));
        assertEquals(Set.of("sistemas"), Formulario.validar(CONDICIONAL, Map.of("sistemas", List.of("Z"))).erros().keySet());
    }

    @Test
    void multiplaVaziaNaoPassaComoObrigatoria() {
        assertEquals(Set.of("sistemas"), Formulario.validar(CONDICIONAL, Map.of("sistemas", List.of())).erros().keySet());
    }

    @Test
    void condicaoSoPodeDependerDePerguntaAnterior() {
        Definicao d = new Definicao(List.of(new Secao("s", List.of(
                new Pergunta("b", "B", "text", false, null, null, null, List.of(new Condicao("a", List.of("x")))),
                new Pergunta("a", "A", "text", false, null, null)))));
        assertFalse(Formulario.validarDefinicao(d).isEmpty());
    }

    @Test
    void soFormularioComMultiplaFicaForaDoWhatsApp() {
        assertTrue(CONDICIONAL.perguntas().get(0).soNoPortal());
        // condição o WhatsApp segue: pula a pergunta oculta
        assertFalse(CONDICIONAL.perguntas().get(1).soNoPortal());
        assertFalse(new Pergunta("a", "A", "radios", true, List.of("x"), null).soNoPortal());
    }

    /** Trecho do formulário "Criação de usuário" do projeto anterior. */
    private static final Definicao CRIACAO = new Definicao(List.of(
            new Secao("Dados do colaborador", List.of(
                    new Pergunta("nome_completo", "Nome completo", "text", true, null, null),
                    new Pergunta("data_nascimento", "Nascimento", "date", true, null, null),
                    new Pergunta("cpf", "CPF", "regex", true, null, "/^[0-9]{11}$/"),
                    new Pergunta("email_superior", "E-mail do superior", "email", true, null, null),
                    new Pergunta("observacao", "Observação", "textarea", false, null, null))),
            new Secao("Acessos", List.of(
                    new Pergunta("usuario_estagiario", "Estagiário?", "radios", true, List.of("nao", "sim"), null)))));

    @Test
    void respostasValidasSaoNormalizadas() {
        Resultado r = Formulario.validar(CRIACAO, Map.of("nome_completo", "  Ana Souza ", "data_nascimento", "1990-05-03",
                "cpf", "12345678901", "email_superior", "Chefe@Empresa.Gov.Br", "usuario_estagiario", "nao", "extra", "x"));
        assertTrue(r.valido(), r.erros().toString());
        assertEquals("Ana Souza", r.respostas().get("nome_completo"));
        assertEquals("03/05/1990", r.respostas().get("data_nascimento"), "data no padrão brasileiro");
        assertEquals("chefe@empresa.gov.br", r.respostas().get("email_superior"));
        assertFalse(r.respostas().containsKey("extra"), "campo que não existe no formulário é descartado");
        assertFalse(r.respostas().containsKey("observacao"), "opcional vazio não entra");
    }

    @Test
    void errosPorPergunta() {
        Resultado r = Formulario.validar(CRIACAO, Map.of("data_nascimento", "31/02/1990", "cpf", "123",
                "email_superior", "sem-arroba", "usuario_estagiario", "talvez"));
        assertEquals(Map.of("nome_completo", "Obrigatório", "data_nascimento", "Data inválida (use dd/mm/aaaa)",
                "cpf", "Formato inválido", "email_superior", "E-mail inválido", "usuario_estagiario", "Opção inválida"), r.erros());
    }

    @Test
    void textoLongoDemais() {
        Resultado r = Formulario.validar(CRIACAO, Map.of("nome_completo", "x".repeat(501)));
        assertTrue(r.erros().get("nome_completo").startsWith("Texto longo demais"));
    }

    @Test
    void definicaoInvalida() {
        Definicao d = new Definicao(List.of(new Secao("S", List.of(
                new Pergunta("Nome Errado", "x", "text", false, null, null),
                new Pergunta("a", "", "cor", false, null, null),
                new Pergunta("b", "B", "select", false, List.of(), null),
                new Pergunta("c", "C", "regex", false, null, "/([/"),
                new Pergunta("c", "C2", "text", false, null, null)))));
        assertEquals(6, Formulario.validarDefinicao(d).size(), Formulario.validarDefinicao(d).toString());
        assertFalse(Formulario.validarDefinicao(new Definicao(List.of())).isEmpty());
    }

    @Test
    void tituloEDescricaoSemInjecaoDeHtml() {
        Map<String, String> resp = Map.of("nome_completo", "<script>x</script> Ana", "cpf", "12345678901");
        assertEquals("Criação de usuário: <script>x</script> Ana", Formulario.titulo("Criação de usuário: {nome_completo}", "p", resp));
        assertEquals("Padrão", Formulario.titulo(null, "Padrão", resp));
        String html = Formulario.descricaoHtml(CRIACAO, resp);
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>"));
        assertFalse(html.contains("Acessos"), "seção sem resposta não aparece");
    }

    @Test
    void regexEstiloJavascriptComFlag() {
        assertNotNull(Formulario.compilar("/^ana$/i"));
        assertTrue(Formulario.compilar("/^ana$/i").matcher("ANA").find());
        assertTrue(Formulario.compilar("^[0-9]+$").matcher("123").find());
        assertNull(Formulario.compilar("/([/"));
    }

    @Test
    void usuarioDeRedeConfereSoOFormato() {
        Definicao d = new Definicao(List.of(new Secao("Acesso", List.of(
                new Pergunta("perfil_referencia", "Colega com o perfil", "usuario", true, null, null)))));
        assertTrue(Formulario.validarDefinicao(d).isEmpty());
        for (String ok : List.of("joao.silva", "PMA\\joao.silva", "joao.silva@pma.local", "jose-maria_2")) {
            assertTrue(Formulario.validar(d, Map.of("perfil_referencia", ok)).valido(), ok);
        }
        for (String ruim : List.of("joao silva", "*)(cn=*", "a;b", "a\\b\\c")) {
            assertEquals("Usuário de rede inválido", Formulario.validar(d, Map.of("perfil_referencia", ruim)).erros()
                    .get("perfil_referencia"), ruim);
        }
    }

    private static final Definicao ACESSO = new Definicao(List.of(new Secao("Acesso", List.of(
            new Pergunta("cpf", "CPF", "cpf", true, null, null),
            new Pergunta("email_superior", "Superior direto", "aprovador", true, null, null),
            new Pergunta("qual_sistema", "Para qual sistema?", "sistema", true, null, null)))));

    @Test
    void cpfConfereOsDigitosVerificadoresEGuardaSoOsNumeros() {
        assertTrue(Formulario.validarDefinicao(ACESSO).isEmpty());
        for (String ok : List.of("52998224725", "529.982.247-25", "111.444.777-35")) {
            Resultado r = Formulario.validar(ACESSO, Map.of("cpf", ok, "email_superior", "a@b.gov.br", "qual_sistema", "X"));
            assertTrue(r.valido(), ok);
            assertEquals(ok.replaceAll("\\D", ""), r.respostas().get("cpf"));
        }
        for (String ruim : List.of("52998224724", "11111111111", "1234567890", "529982247251", "abc.def.ghi-jk")) {
            assertEquals("CPF inválido", Formulario.validar(ACESSO, Map.of("cpf", ruim)).erros().get("cpf"), ruim);
        }
    }

    @Test
    void aprovadorEUmEmailESistemaEUmTexto() {
        Resultado r = Formulario.validar(ACESSO, Map.of("cpf", "52998224725", "email_superior", "Chefe@Prefeitura.gov.br",
                "qual_sistema", "PEC - ESUS"));
        assertTrue(r.valido());
        assertEquals("chefe@prefeitura.gov.br", r.respostas().get("email_superior"));
        assertEquals("PEC - ESUS", r.respostas().get("qual_sistema"));
        assertEquals("E-mail inválido", Formulario.validar(ACESSO, Map.of("email_superior", "Fulano de Tal")).erros()
                .get("email_superior"));
    }

    @Test
    void confirmarVemDoJsonESobreviveAoSemObrigatorios() throws Exception {
        Definicao d = new com.fasterxml.jackson.databind.ObjectMapper().readValue("""
                {"secoes":[{"nome":"s","perguntas":[
                  {"name":"email_pessoal","label":"E-mail pessoal","type":"email","required":true,"confirmar":true},
                  {"name":"nome","label":"Nome","type":"text","required":true}]}]}""", Definicao.class);
        assertEquals(Boolean.TRUE, d.perguntas().get(0).confirmar());
        assertNull(d.perguntas().get(1).confirmar());
        assertEquals(Boolean.TRUE, Formulario.semObrigatorios(d).perguntas().get(0).confirmar());
    }

    @Test
    void cnsConfereODigitoEGuardaSoOsNumeros() {
        Definicao d = new Definicao(List.of(new Secao("s", List.of(new Pergunta("cns", "CNS", "cns", true, null, null)))));
        // 1/2: vindos do PIS (inclusive o caso do dígito 10, que leva "001"); 7/8/9: soma múltipla de 11
        for (String ok : List.of("100000000000007", "123456789010000", "298765432100018", "700000000000005", "1234 5678 9010 000")) {
            Resultado r = Formulario.validar(d, Map.of("cns", ok));
            assertTrue(r.valido(), ok);
            assertEquals(ok.replaceAll("\\D", ""), r.respostas().get("cns"));
        }
        for (String ruim : List.of("100000000000008", "298765432100008", "700000000000006", "300000000000000", "12345678901000")) {
            assertEquals("CNS inválido", Formulario.validar(d, Map.of("cns", ruim)).erros().get("cns"), ruim);
        }
    }

    private static final Definicao SAUDE = new Definicao(List.of(new Secao("s", List.of(
            new Pergunta("qual_sistema", "Sistema", "sistema", true, null, null),
            new Pergunta("cbo", "Cargo", "ocupacao", true, null, null),
            new Pergunta("cns", "CNS", "cns", true, null, null, null,
                    List.of(new Condicao("qual_sistema", List.of("dados_saude")))),
            new Pergunta("micro_area", "Microárea", "text", true, null, null, null,
                    List.of(new Condicao("qual_sistema", List.of("dados_saude")), new Condicao("cbo", List.of("microarea"))))))));

    /** Como o serviço: PEC pede os dados da Saúde; agente comunitário pede a microárea. */
    private static final Marcadores MARCADORES = (p, v) -> switch (p.type()) {
        case "sistema" -> "PEC - ESUS".equals(v) ? Set.of("escopo:saude", "dados_saude") : Set.of("escopo:geral");
        case "ocupacao" -> "Agente comunitário de saúde".equals(v) ? Set.of("microarea") : Set.of();
        default -> Set.of();
    };

    @Test
    void condicaoCasaComOsMarcadoresDaOpcaoEscolhida() {
        // sistema que não pede: a seção some e o que vier dela é descartado
        Resultado geral = Formulario.validar(SAUDE, Map.of("qual_sistema", "SEI", "cbo", "Assistente", "cns", "x"), MARCADORES);
        assertTrue(geral.valido());
        assertFalse(geral.respostas().containsKey("cns"));
        // da Saúde: o CNS passa a ser obrigatório; a microárea só para quem a ocupação pede
        Resultado pec = Formulario.validar(SAUDE, Map.of("qual_sistema", "PEC - ESUS", "cbo", "Assistente"), MARCADORES);
        assertEquals(Set.of("cns"), pec.erros().keySet());
        Resultado acs = Formulario.validar(SAUDE, Map.of("qual_sistema", "PEC - ESUS", "cbo", "Agente comunitário de saúde",
                "cns", "700000000000005"), MARCADORES);
        assertEquals(Set.of("micro_area"), acs.erros().keySet());
        // sem marcadores (sem banco), a condição só casa com o próprio valor
        assertTrue(Formulario.validar(SAUDE, Map.of("qual_sistema", "PEC - ESUS", "cbo", "Assistente")).valido());
    }

    @Test
    void visivelPelasRespostasDadasAteAqui() {
        Pergunta cns = SAUDE.perguntas().get(2);
        Pergunta micro = SAUDE.perguntas().get(3);
        assertFalse(Formulario.visivel(SAUDE, cns, Map.of(), MARCADORES));
        assertFalse(Formulario.visivel(SAUDE, cns, Map.of("qual_sistema", "SEI"), MARCADORES));
        assertTrue(Formulario.visivel(SAUDE, cns, Map.of("qual_sistema", "PEC - ESUS"), MARCADORES));
        assertTrue(Formulario.visivel(SAUDE, micro, Map.of("qual_sistema", "PEC - ESUS", "cbo", "Agente comunitário de saúde"), MARCADORES));
        assertFalse(Formulario.visivel(SAUDE, micro, Map.of("qual_sistema", "SEI", "cbo", "Agente comunitário de saúde"), MARCADORES));
    }

    @Test
    void soNoPortalSoAMultiplaEscolha() {
        assertFalse(SAUDE.perguntas().get(2).soNoPortal());
        assertTrue(new Pergunta("x", "X", "multipla", true, List.of("a", "b"), null).soNoPortal());
    }

    /** Definições como a V128 deixa os formulários 1.x (exportadas do banco); -Dformularios.v128=arquivo para conferir. */
    @Test
    void definicoesDaMigracaoSaoValidas() throws Exception {
        String arquivo = System.getProperty("formularios.v128");
        org.junit.jupiter.api.Assumptions.assumeTrue(arquivo != null);
        Map<String, Definicao> defs = new com.fasterxml.jackson.databind.ObjectMapper().readValue(new java.io.File(arquivo),
                new com.fasterxml.jackson.core.type.TypeReference<Map<String, Definicao>>() {
                });
        defs.forEach((codigo, d) -> assertEquals(List.of(), Formulario.validarDefinicao(d), codigo));
    }

}
