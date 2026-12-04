package cn.iocoder.yudao.module.assistente.service;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AlertaVOs;
import cn.iocoder.yudao.module.logs.controller.admin.vo.LogsVOs;
import cn.iocoder.yudao.module.logs.service.ConsultaLogsService;
import cn.iocoder.yudao.module.logs.service.PainelLogsService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import cn.iocoder.yudao.module.inventario.dal.dataobject.AtivoDO;
import cn.iocoder.yudao.module.inventario.dal.mysql.CmdbAtivoMapper;
import cn.iocoder.yudao.module.inventario.service.AlertaInventarioService;
import cn.iocoder.yudao.module.inventario.service.ConsistenciaInventarioService;
import cn.iocoder.yudao.module.identidade.service.HigieneAdService;
import cn.iocoder.yudao.module.inventario.service.AtivoService;
import cn.iocoder.yudao.module.inventario.service.RenovacaoInventarioService;
import cn.iocoder.yudao.module.inventario.service.UnidadeRedeService;
import cn.iocoder.yudao.module.inventario.service.LicencaInventarioService;
import cn.iocoder.yudao.module.inventario.service.RedeService;
import cn.iocoder.yudao.module.inventario.service.PacoteService;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.PacoteVOs;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.RedeVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ChamadoVOs;
import cn.iocoder.yudao.module.atendimento.controller.admin.vo.AtendimentoVOs;
import cn.iocoder.yudao.module.atendimento.service.ConversaService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.GovernancaVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.ItilVOs;
import cn.iocoder.yudao.module.itsm.service.MudancaService;
import cn.iocoder.yudao.module.itsm.service.ProblemaService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.KbVOs;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.TelefoneVOs;
import cn.iocoder.yudao.module.itsm.service.ChamadoService;
import cn.iocoder.yudao.module.itsm.service.KbService;
import cn.iocoder.yudao.module.itsm.controller.admin.vo.EstoqueVOs;
import cn.iocoder.yudao.module.itsm.service.EstoqueService;
import cn.iocoder.yudao.module.itsm.service.TelefoneService;
import cn.iocoder.yudao.module.itsm.service.gov.LicencaService;
import cn.iocoder.yudao.module.monitoramento.controller.admin.vo.MonitorVOs;
import cn.iocoder.yudao.module.monitoramento.dal.dataobject.MonitorDO;
import cn.iocoder.yudao.module.monitoramento.dominio.Estados;
import cn.iocoder.yudao.module.monitoramento.service.MonitorService;
import cn.iocoder.yudao.module.system.controller.admin.monitor.vo.MonitorModuloVOs;
import cn.iocoder.yudao.module.system.dal.dataobject.monitor.MonitorUnitDO;
import cn.iocoder.yudao.module.system.dal.mysql.monitor.MonitorUnitMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.monitor.fonte.MonitorFontes;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Ferramentas do assistente interno. Rodam na requisição de quem pergunta e são só de leitura, menos
 * {@code corrigir_inventario}, que exige a permissão de alterar ativos e a confirmação da pessoa. As
 * permissões e o escopo de unidade do perfil valem como nas telas. Uma ferramenta só é oferecida ao modelo se a
 * pessoa tiver a permissão dela, e a permissão é conferida de novo na execução.
 */
@Slf4j
@Component
public class FerramentasInternas {

    /** Tamanho máximo do resultado de uma ferramenta devolvido ao modelo */
    static final int MAXIMO_RESULTADO = 14_000;
    /** Pelo MCP o cliente (Claude Code, Claude Desktop) tem bem mais contexto que o modelo do Assistente */
    static final int MAXIMO_RESULTADO_MCP = 60_000;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private AtivoService ativoService;
    @Resource
    private UnidadeRedeService unidadeRedeService;
    @Resource
    private RenovacaoInventarioService renovacaoInventarioService;
    @Resource
    private cn.iocoder.yudao.module.identidade.service.HigieneAdService higieneAdService;
    @Resource
    private cn.iocoder.yudao.module.inventario.service.SoftwareDesatualizadoService softwareDesatualizadoService;
    @Resource
    @org.springframework.context.annotation.Lazy
    private IntegridadeService integridadeService;
    @Resource
    private CmdbAtivoMapper cmdbAtivoMapper;
    @Resource
    private AlertaInventarioService alertaInventarioService;
    @Resource
    private ConsistenciaInventarioService consistenciaInventarioService;
    @Resource
    private LicencaInventarioService licencaInventarioService;
    @Resource
    private LicencaService licencaService;
    @Resource
    private RedeService redeService;
    @Resource
    private PacoteService pacoteService;
    @Resource
    private ChamadoService chamadoService;
    @Resource
    private KbService kbService;
    @Resource
    private ProblemaService problemaService;
    @Resource
    private MudancaService mudancaService;
    @Resource
    private ConversaService conversaService;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private DeptMapper deptMapper;
    @Resource
    private MonitorFontes.Links fonteLinks;
    @Resource
    private MonitorService monitorService;
    @Resource
    private MonitorUnitMapper monitorUnitMapper;
    @Resource
    private ConsultaLogsService consultaLogsService;
    @Resource
    private PainelLogsService painelLogsService;
    @Resource
    private TelefoneService telefoneService;
    @Resource
    private EstoqueService estoqueService;

    /** Uma ferramenta: nome, o que faz, parâmetros (JSON Schema), permissões (qualquer uma serve; vazio = todos). */
    private record Ferramenta(String nome, String descricao, Map<String, Object> parametros, String[] permissoes,
                              Function<Contexto, Object> executar) {
    }

    /** Argumentos do modelo e a pessoa que perguntou. */
    record Contexto(Map<String, Object> args, Long userId) {
        String texto(String k) {
            Object v = args.get(k);
            return v == null || v.toString().isBlank() ? null : v.toString().trim();
        }

        Integer inteiro(String k) {
            Object v = args.get(k);
            if (v instanceof Number n) {
                return n.intValue();
            }
            try {
                return v == null ? null : Integer.valueOf(v.toString().trim().replace("#", ""));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        int limite(int padrao, int maximo) {
            Integer l = inteiro("limite");
            return l == null || l < 1 ? padrao : Math.min(l, maximo);
        }
    }

    private final Map<String, Ferramenta> ferramentas = new LinkedHashMap<>();

    public FerramentasInternas() {
        // ---------------------------------------------------------------- inventário
        registrar("buscar_ativos", "Procura computadores e outros ativos do inventário (CMDB). Use os filtros que a pergunta"
                        + " indicar; todos são opcionais. Devolve o total e os primeiros resultados.",
                props(p("busca", "string", "Parte do nome, patrimônio, série, IP ou login do usuário"),
                        p("tipo", "string", "computador (desktop + notebook; use para \"computadores\" ou \"máquinas\") | desktop | notebook"
                                + " | servidor | virtual | impressora | monitor | rede | telefone | outro"),
                        p("sistema", "string", "Nome do sistema operacional, ou parte dele (ex.: Windows 10)"),
                        p("fabricante", "string", "Fabricante (ex.: Dell)"), p("modelo", "string", "Modelo (ex.: OptiPlex 7090)"),
                        p("antivirus", "string", "ativo | desatualizado | ausente | desconhecido"),
                        p("disco", "string", "Tipo de disco: com_ssd (só SSD ou SSD + HD) | ssd (só SSD) | hdd (só HD) | misto | desconhecido"),
                        p("alerta", "string", "sem_suporte | antivirus | sem_contato"),
                        p("situacao", "string", "em_uso | estoque | manutencao | baixado (padrão: todos menos os baixados)"),
                        p("unidade", "string", "Nome (ou parte) da unidade, como em Unidades e endereços"),
                        p("pessoa", "string", "Nome ou login da pessoa que usa a máquina"),
                        p("software", "string", "Nome de um software instalado"),
                        p("memoria_min_gb", "integer", "Memória mínima em GB"), p("memoria_max_gb", "integer", "Memória máxima em GB"),
                        p("limite", "integer", "Quantos resultados (padrão 20, máximo 50)")),
                new String[]{"inventario:ativo:query"}, this::buscarAtivos);
        registrar("detalhar_ativo", "Detalhe de um ativo: hardware, peças, softwares instalados, alertas abertos e chamados ligados.",
                props(p("id", "integer", "Número do ativo (de buscar_ativos)"), p("nome", "string", "Nome da máquina, se não souber o número")),
                new String[]{"inventario:ativo:query"}, this::detalharAtivo);
        registrar("resumo_inventario", "Quantidades do inventário agrupadas por um campo, mais os totais de alertas. Aceita os mesmos"
                        + " filtros de buscar_ativos para comparar: por exemplo, agrupar_por=unidade com disco=hdd responde \"quais"
                        + " unidades têm mais computadores sem SSD\"; com alerta=sem_suporte, \"Windows sem suporte por unidade\"."
                        + " Por unidade, os subsetores entram na unidade \"mãe\". Para o tipo de disco (SSD/HD), agrupe por disco:"
                        + " \"desconhecido\" é disco cujo modelo não diz se é SSD ou HD, e \"(sem informação)\" são ativos sem discos"
                        + " informados (impressoras, cadastros manuais).",
                props(p("agrupar_por", "string", "sistema | fabricante | modelo | tipo | disco | antivirus | situacao | unidade | origem"),
                        p("tipo", "string", "computador (desktop + notebook) | desktop | notebook | servidor | virtual | impressora"
                                + " | monitor | rede | telefone | outro"),
                        p("sistema", "string", "Nome do sistema operacional, ou parte dele (ex.: Windows 10)"),
                        p("fabricante", "string", "Fabricante (ex.: Dell)"),
                        p("antivirus", "string", "ativo | desatualizado | ausente | desconhecido"),
                        p("disco", "string", "com_ssd (só SSD ou SSD + HD) | ssd | hdd (só HD) | misto | desconhecido"),
                        p("alerta", "string", "sem_suporte | antivirus | sem_contato"),
                        p("situacao", "string", "em_uso | estoque | manutencao | baixado (padrão: todos menos os baixados)"),
                        p("unidade", "string", "Nome (ou parte) da unidade, como em Unidades e endereços"),
                        p("memoria_min_gb", "integer", "Memória mínima em GB"), p("memoria_max_gb", "integer", "Memória máxima em GB")),
                new String[]{"inventario:ativo:query"}, this::resumoInventario);
        registrar("buscar_softwares", "Catálogo de softwares encontrados nas máquinas, com quantas instalações e as licenças ligadas.",
                props(p("busca", "string", "Parte do nome do software ou da editora"), p("limite", "integer", "Padrão 20, máximo 50")),
                new String[]{"inventario:ativo:query"}, this::buscarSoftwares);
        registrar("alertas_inventario", "Alertas do inventário (sistema sem suporte, antivírus, disco cheio, sem comunicação, licença excedida).",
                props(p("regra", "string", "sem_suporte | antivirus | disco_cheio | sem_contato | licenca_excedida"),
                        p("situacao", "string", "abertos (padrão) | encerrados | todos"), p("limite", "integer", "Padrão 20, máximo 50")),
                new String[]{"inventario:ativo:query"}, this::alertas);
        registrar("plano_renovacao", "Plano de renovação dos computadores (desktop e notebook) em uso: quantos substituir (até 4 GB,"
                        + " ou sistema sem suporte com menos de 8 GB) e quantos melhorar (HD → SSD, mais memória, atualizar o sistema),"
                        + " por unidade (subsetores na unidade \"mãe\"), com exemplos de máquinas. Use para \"quais unidades mais"
                        + " precisam de troca\", \"quantas máquinas precisamos comprar\" ou \"quantos SSDs comprar\".",
                props(p("unidade", "string", "Nome (ou parte) da unidade; sem unidade, todas"),
                        p("limite", "integer", "Quantas máquinas de exemplo listar. Padrão 15, máximo 50")),
                new String[]{"inventario:ativo:query"}, this::planoRenovacao);
        registrar("softwares_desatualizados", "Softwares desatualizados e sem suporte nos computadores em uso, pelas regras"
                        + " cadastradas (navegadores e utilitários atrás da versão mais recente do parque, abaixo da versão mínima, ou"
                        + " sem suporte do fabricante como Office 2016/2019, Flash e Java 7) e suspeitos ou não autorizados (ativador"
                        + " pirata, programa indesejado, AnyDesk/TeamViewer instalado fora da TI). Devolve o resumo por regra e os"
                        + " computadores com problema. Use para \"quais máquinas têm Office 2016\", \"Chrome desatualizado\","
                        + " \"tem KMSpico em alguma máquina\" ou \"software sem suporte por unidade\". Não é antivírus: só vê o que"
                        + " está instalado.",
                props(p("unidade", "string", "Nome (ou parte) da unidade; sem unidade, todas"),
                        p("regra", "string", "Nome (ou parte) da regra, ex.: Chrome, Office 2016; vazio = todas"),
                        p("limite", "integer", "Quantos computadores listar. Padrão 30, máximo 100")),
                new String[]{"inventario:ativo:query"}, this::softwaresDesatualizados);
        registrar("integridade_coti", "Checkup do CO-TI numa resposta só: backup (último, falha, atraso), espaço em disco, rotinas"
                        + " agendadas com erro ou paradas, filas de e-mail e webhooks, migrações do banco, inconsistências do inventário"
                        + " (unidade, usuário, patrimônio faltando ou repetido, setores fora de unidade, unidades sem faixa de IP) e"
                        + " alertas abertos. Cada item vem com o nível (ok, atencao, problema), um resumo e o detalhe. Use para"
                        + " \"como está o sistema\", \"checkup\" ou \"integridade\".",
                props(), new String[]{"infra:capacidade:query", "inventario:ativo:query"}, c -> integridadeService.verificar(c.userId()));
        registrar("higiene_ad", "Higiene do Active Directory (última varredura diária, só leitura): contas ativas de pessoas desativadas"
                        + " no CO-TI, contas sem uso, privilegiadas (administradores), com senha que nunca expira ou antiga. Use para"
                        + " \"contas inativas no AD\", \"quem ainda tem acesso e saiu\", \"quem é administrador do domínio\".",
                props(p("dias_sem_login", "integer", "Sem login há mais de quantos dias (padrão 90, mínimo 30)"),
                        p("dias_senha", "integer", "Senha sem troca há mais de quantos dias (padrão 180)"),
                        p("achado", "string", "desativado_no_coti | sem_uso | privilegiada | senha_nunca_expira | senha_antiga (vazio = todos)"),
                        p("limite", "integer", "Quantas contas listar. Padrão 30, máximo 100")),
                new String[]{"infra:ad:query"}, this::higieneAd);
        registrar("inconsistencias_inventario", "Verifica os ativos do inventário cuja unidade ou usuário não batem com as"
                        + " regras exatas: unidade = a escolhida à mão, senão a da faixa de IP (Unidades e endereços) do primeiro IP da"
                        + " máquina que cai numa faixa, senão nenhuma; usuário = a pessoa do portal dona do login que o agente informou."
                        + " Devolve as contagens, exemplos (atual → correto, com o motivo), as redes sem faixa cadastrada, os setores"
                        + " fora de qualquer unidade (máquinas que aparecem sem unidade) e as unidades sem faixa de IP.",
                props(p("limite", "integer", "Quantos exemplos listar. Padrão 30, máximo 60")),
                new String[]{"inventario:ativo:query"}, this::inconsistencias);
        registrar("corrigir_inventario", "ALTERA DADOS: corrige a unidade e/ou o usuário dos ativos apontados por"
                        + " inconsistencias_inventario, pelas mesmas regras, com registro no histórico de cada ativo. Só chame depois de"
                        + " mostrar o que vai mudar e a pessoa confirmar explicitamente nesta conversa; passe confirmado=true.",
                props(p("tipos", "string", "unidade | usuario | unidade,usuario (padrão: os dois)"),
                        p("confirmado", "boolean", "true só depois de a pessoa confirmar a correção")),
                new String[]{"inventario:ativo:update"}, this::corrigirInventario);
        registrar("licencas", "Licenças de software (ITSM) com quantidade comprada, usos registrados e instalações encontradas pelo inventário.",
                props(p("busca", "string", "Software, edição ou fabricante"), p("limite", "integer", "Padrão 20, máximo 50")),
                new String[]{"itsm:licenca:query"}, this::licencas);
        registrar("rede_descoberta", "Equipamentos encontrados na varredura da rede (IPDiscover): sub-redes e o que não está cadastrado.",
                props(p("subrede", "string", "Sub-rede (ex.: 10.20.5.0); vazio = resumo de todas"),
                        p("situacao", "string", "desconhecidos (padrão) | conhecidos | ignorados | todos"),
                        p("busca", "string", "IP, MAC ou nome"), p("limite", "integer", "Padrão 30, máximo 80")),
                new String[]{"inventario:ativo:query"}, this::rede);
        registrar("pacotes", "Pacotes de software implantados pelos agentes OCS e a situação em cada máquina.",
                props(p("pacote", "string", "Parte do nome do pacote; vazio = todos, só com as contagens"),
                        p("situacao", "string", "aguardando | notificado | sucesso | erro | cancelado"),
                        p("limite", "integer", "Padrão 30, máximo 80")),
                new String[]{"inventario:pacote:query"}, this::pacotes);
        // ---------------------------------------------------------------- Service Desk
        registrar("buscar_chamados", "Procura chamados do Service Desk.",
                props(p("busca", "string", "Número (#123) ou parte do título"),
                        p("fila", "string", "abertos (padrão) | novos | pendentes | sla (prazo vencido) | solucionados | fechados | todos"),
                        p("limite", "integer", "Padrão 15, máximo 40")),
                new String[]{"itsm:chamado:query"}, this::buscarChamados);
        registrar("painel_service_desk", "Quantidades da fila do Service Desk (abertos, novos, pendentes, SLA vencido...).",
                props(), new String[]{"itsm:chamado:query"}, c -> chamadoService.contagens());
        registrar("detalhar_chamado", "Detalhe de um chamado e o andamento (acompanhamentos, tarefas, solução).",
                props(p("numero", "integer", "Número do chamado")), new String[0], this::detalharChamado);
        registrar("meus_chamados", "Chamados em que a pessoa que pergunta é solicitante ou observadora.",
                props(p("somente_abertos", "boolean", "Padrão true")), new String[0], this::meusChamados);
        registrar("buscar_base_conhecimento", "Procura artigos da base de conhecimento e devolve o texto dos mais relevantes.",
                props(p("consulta", "string", "Assunto ou palavras-chave")), new String[0], this::baseConhecimento);
        registrar("buscar_problemas", "Problemas (gestão de problemas ITIL): causa de incidentes repetidos.",
                props(p("busca", "string", "Número ou parte do título"), p("fila", "string", "abertos (padrão) | encerrados | todos"),
                        p("limite", "integer", "Padrão 15, máximo 40")),
                new String[]{"itsm:problema:query"}, c -> itil(c, true));
        registrar("buscar_mudancas", "Mudanças (gestão de mudanças ITIL): o que vai ser alterado no ambiente e quando.",
                props(p("busca", "string", "Número ou parte do título"),
                        p("fila", "string", "abertos (padrão) | aprovacao (aguardando aprovação) | agenda | encerrados | todos"),
                        p("limite", "integer", "Padrão 15, máximo 40")),
                new String[]{"itsm:mudanca:query"}, c -> itil(c, false));
        registrar("buscar_conversas", "Conversas do atendimento (WhatsApp, Telegram, Instagram, e-mail, widget).",
                props(p("busca", "string", "Nome ou telefone do contato, ou texto"),
                        p("situacao", "string", "abertas (padrão) | pendentes | resolvidas"),
                        p("limite", "integer", "Padrão 15, máximo 40")),
                new String[]{"atendimento:conversa:query"}, this::conversas);
        // ---------------------------------------------------------------- pessoas e Centro de Operações
        registrar("buscar_pessoas", "Procura pessoas cadastradas (nome, login, e-mail, unidade, setor, celular) e as máquinas que"
                        + " usam. Com unidade, lista quem trabalha nela (com os subsetores) e devolve o total: use para \"quem"
                        + " trabalha na UPA Central\" ou \"quantas pessoas tem na unidade X\".",
                props(p("busca", "string", "Nome, login ou e-mail (opcional quando há unidade)"),
                        p("unidade", "string", "Nome (ou parte) da unidade, como em Unidades e endereços"),
                        p("limite", "integer", "Padrão 10, máximo 30")),
                new String[]{"system:user:query"}, this::buscarPessoas);
        registrar("buscar_contatos", "Lista de ramais e telefones: ramal, fixo, celular e WhatsApp de pessoas, salas e serviços, e os contatos"
                        + " de emergência de cada unidade. Use para saber com quem falar em uma unidade ou qual é o número de alguém."
                        + " Se o resultado trouxer aviso de link fora, indique primeiro o celular ou o WhatsApp, porque o ramal pode"
                        + " não funcionar. Celular restrito não é entregue: nunca tente adivinhar o número nem procurá-lo em outra consulta.",
                props(p("busca", "string", "Nome, setor, e-mail ou número"),
                        p("unidade", "string", "Nome (ou parte) da unidade, por exemplo UPA Central"),
                        p("so_emergencia", "boolean", "true para trazer só os contatos de emergência"),
                        p("limite", "integer", "Padrão 15, máximo 40")),
                new String[]{"itsm:telefone:query"}, this::buscarContatos);
        registrar("buscar_estoque", "Estoque da GTI: celulares, chips, memórias, HDs, monitores e outros itens guardados ou entregues,"
                        + " com situação, saldo, com quem está e garantia. Use para saber o que há disponível ou quem está com um item.",
                props(p("busca", "string", "Descrição, IMEI, linha, patrimônio ou nome de quem está com o item"),
                        p("tipo", "string", "Nome (ou parte) do tipo, por exemplo Celular"),
                        p("situacao", "string", "disponivel | em_uso | manutencao | baixado"),
                        p("estoque_baixo", "boolean", "true para trazer só os itens no mínimo ou abaixo"),
                        p("garantia_dias", "integer", "Só os com garantia terminando nestes dias"),
                        p("limite", "integer", "Padrão 20, máximo 50")),
                new String[]{"itsm:estoque:query"}, this::buscarEstoque);
        registrar("status_links", "Links e serviços monitorados no Centro de Operações: estado, latência e disponibilidade.",
                props(p("filtro", "string", "todos (padrão) | down | lento | ou parte do nome"), p("limite", "integer", "Padrão 30, máximo 80")),
                new String[]{"system:monitor-links:query"}, this::links);
        registrar("monitores", "Monitores de disponibilidade (sites, sistemas, links, portas, DNS): estado, desde quando,"
                        + " tempo de resposta, disponibilidade de 24 h e 30 dias, chamado aberto. Com um só resultado, traz também as"
                        + " últimas mudanças de estado (quedas e quanto duraram).",
                props(p("busca", "string", "Parte do nome, do endereço ou da descrição"),
                        p("situacao", "string", "problema (fora ou pendente) | fora | pendente | no_ar | manutencao | pausado | todos (padrão)"),
                        p("unidade", "string", "Nome (ou parte) da unidade"), p("limite", "integer", "Padrão 20, máximo 50")),
                new String[]{"monitoramento:monitor:query"}, this::monitores);
        // logs: as mesmas consultas dos painéis (contar e ranking dão números exatos; buscar devolve exemplos)
        registrar("buscar_logs", "Mensagens de log (as mais recentes primeiro), com o total encontrado. Use para ver "
                        + "exemplos e detalhes; para quantidades use contar_logs e para \"quem mais/quais mais\" use "
                        + "ranking_logs. " + GUIA_LOGS,
                props(P_CONSULTA, P_FLUXO, P_PERIODO, P_DE, P_ATE, p("limite", "integer", "Padrão 20, máximo 60")),
                new String[]{"logs:consultar"}, this::buscarLogs);
        registrar("contar_logs", "Conta mensagens de log (ou valores distintos de um campo) no período e no período "
                        + "anterior de mesmo tamanho, para comparar. " + GUIA_LOGS,
                props(P_CONSULTA, P_FLUXO, P_PERIODO, P_DE, P_ATE,
                        p("distinto", "string", "Conta valores diferentes deste campo em vez de mensagens (ex.: usuario = "
                                + "quantas pessoas; srcip = quantos computadores)"), P_MEDIR),
                new String[]{"logs:consultar"}, this::contarLogs);
        registrar("ranking_logs", "Valores mais frequentes de um campo nos logs, com a quantidade de cada (ex.: sites mais "
                        + "acessados, contas com mais falhas de logon, quem mais apagou arquivos), ou os que mais "
                        + "consumiram banda (medir=bytes). " + GUIA_LOGS,
                props(p("campo", "string", "Campo agrupado (obrigatório): hostname, srcip, catdesc, usuario, computador, "
                                + "origem, aplicacao, objeto, compartilhamento, event_id..."),
                        P_CONSULTA, P_FLUXO, P_PERIODO, P_DE, P_ATE, P_MEDIR,
                        p("limite", "integer", "Quantos itens. Padrão 10, máximo 50")),
                new String[]{"logs:consultar"}, this::rankingLogs);
        registrar("paineis_logs", "Painéis de logs da tela (Contas, Máquinas, Arquivos, Firewall) e a consulta exata de "
                        + "cada quadro. Use quando a pergunta citar um quadro ou para reaproveitar a consulta dele.",
                props(), new String[]{"logs:consultar"}, c -> paineisLogs());
    }

    // ======================================================================================= catálogo

    /** Ferramentas que esta pessoa pode usar, no formato "tools" da API compatível com OpenAI. */
    public List<Map<String, Object>> definicoes(Long userId) {
        List<Map<String, Object>> l = new ArrayList<>();
        for (Ferramenta f : ferramentas.values()) {
            if (permitido(f, userId)) {
                l.add(Map.of("type", "function", "function", Map.of("name", f.nome(), "description", f.descricao(), "parameters", f.parametros())));
            }
        }
        return l;
    }

    /** Ferramentas que alteram dados: ficam fora do MCP (só leitura) */
    static final Set<String> ALTERAM = Set.of("corrigir_inventario");

    /** Para o MCP: as ferramentas desta pessoa que só leem, com nome, descrição e o JSON Schema dos parâmetros. */
    public List<Map<String, Object>> definicoesSoLeitura(Long userId) {
        List<Map<String, Object>> l = new ArrayList<>();
        for (Ferramenta f : ferramentas.values()) {
            if (!ALTERAM.contains(f.nome()) && permitido(f, userId)) {
                l.add(Map.of("name", f.nome(), "description", f.descricao(), "inputSchema", f.parametros()));
            }
        }
        return l;
    }

    /** Para o MCP: como {@link #executar}, recusando o que altera dados. */
    public String executarSoLeitura(String nome, Map<String, Object> args, Long userId) {
        if (ALTERAM.contains(nome)) {
            return JsonUtils.toJsonString(Map.of("erro", "esta ferramenta altera dados e não está disponível pelo MCP (só leitura)"));
        }
        return executar(nome, args, userId, MAXIMO_RESULTADO_MCP);
    }

    /** Executa e devolve o resultado em JSON (o modelo lê). Erros viram {"erro": ...}. */
    public String executar(String nome, Map<String, Object> args, Long userId) {
        return executar(nome, args, userId, MAXIMO_RESULTADO);
    }

    private String executar(String nome, Map<String, Object> args, Long userId, int maximo) {
        Ferramenta f = ferramentas.get(nome);
        if (f == null) {
            return JsonUtils.toJsonString(Map.of("erro", "ferramenta desconhecida: " + nome));
        }
        if (!permitido(f, userId)) {
            return JsonUtils.toJsonString(Map.of("erro", "a pessoa não tem permissão para esta consulta"));
        }
        try {
            String json = JsonUtils.toJsonString(f.executar().apply(new Contexto(args == null ? Map.of() : args, userId)));
            return json.length() > maximo ? json.substring(0, maximo) + "… (resultado cortado; refine a busca)" : json;
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException e) {
            return JsonUtils.toJsonString(Map.of("erro", e.getMessage()));
        } catch (RuntimeException e) {
            log.warn("[assistente] ferramenta {} falhou: {}", nome, e.getMessage());
            return JsonUtils.toJsonString(Map.of("erro", "falha na consulta"));
        }
    }

    private boolean permitido(Ferramenta f, Long userId) {
        return f.permissoes().length == 0 || permissionApi.hasAnyPermissions(userId, f.permissoes());
    }

    private void registrar(String nome, String descricao, Map<String, Object> parametros, String[] permissoes, Function<Contexto, Object> fn) {
        ferramentas.put(nome, new Ferramenta(nome, descricao, parametros, permissoes, fn));
    }

    @SafeVarargs
    private static Map<String, Object> props(Map.Entry<String, Object>... ps) {
        Map<String, Object> propriedades = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : ps) {
            propriedades.put(e.getKey(), e.getValue());
        }
        return Map.of("type", "object", "properties", propriedades);
    }

    private static Map.Entry<String, Object> p(String nome, String tipo, String descricao) {
        return Map.entry(nome, Map.of("type", tipo, "description", descricao));
    }

    // ======================================================================================= inventário

    /**
     * Filtros comuns de buscar_ativos e resumo_inventario. {@code sistemas} traz os nomes de sistema operacional que
     * casaram com o texto (pode ser mais de um: "Windows 10" casa com Pro e Enterprise); {@code erro} é a resposta
     * pronta quando algum filtro não acha nada ou precisa que a pessoa escolha.
     */
    private record FiltroAtivos(AtivoVOs.PaginaReq req, Map<String, Object> obs, List<String> sistemas, Map<String, Object> erro) {
    }

    private FiltroAtivos filtroAtivos(Contexto c) {
        AtivoVOs.PaginaReq req = new AtivoVOs.PaginaReq();
        Map<String, Object> obs = new LinkedHashMap<>();
        req.setBusca(c.texto("busca"));
        req.setTipo(c.texto("tipo"));
        req.setFabricante(c.texto("fabricante"));
        req.setModelo(c.texto("modelo"));
        req.setAntivirus(c.texto("antivirus"));
        req.setDiscoTipo(c.texto("disco"));
        req.setAlerta(c.texto("alerta"));
        // máquina baixada não "tem" mais na unidade: só entra na conta se a pergunta pedir os baixados
        req.setSituacao(Optional.ofNullable(c.texto("situacao")).orElse("nao_baixado"));
        req.setMemoriaMinGb(c.inteiro("memoria_min_gb"));
        req.setMemoriaMaxGb(c.inteiro("memoria_max_gb"));
        List<String> sistemas = null;
        String sistema = c.texto("sistema");
        if (sistema != null) {
            // o modelo costuma dar só parte do nome ("Windows 10"): escolhe os nomes existentes que contêm o texto
            sistemas = ativoService.opcoes().getSistemas().stream().map(m -> String.valueOf(m.get("valor")))
                    .filter(v -> semAcento(v).contains(semAcento(sistema))).toList();
            if (sistemas.isEmpty()) {
                return new FiltroAtivos(req, obs, sistemas,
                        Map.of("total", 0, "observacao", "nenhum sistema operacional com '" + sistema + "' no inventário"));
            }
            if (sistemas.size() == 1) {
                req.setSistema(sistemas.get(0));
            }
        }
        String unidade = c.texto("unidade");
        if (unidade != null) {
            Object escolha = escolherUnidade(unidade);
            if (!(escolha instanceof Map.Entry<?, ?> u)) {
                @SuppressWarnings("unchecked")
                Map<String, Object> erro = (Map<String, Object>) escolha;
                return new FiltroAtivos(req, obs, sistemas, erro);
            }
            req.setDeptId((Long) u.getKey());
            obs.put("unidade", u.getValue() + " (com os subsetores)");
        }
        String pessoa = c.texto("pessoa");
        if (pessoa != null) {
            AdminUserDO u = pessoas(pessoa, 1).stream().findFirst().orElse(null);
            if (u == null) {
                return new FiltroAtivos(req, obs, sistemas, Map.of("total", 0, "observacao", "nenhuma pessoa com '" + pessoa + "'"));
            }
            req.setUsuarioId(u.getId());
            obs.put("pessoa", u.getNickname() + " (" + u.getUsername() + ")");
        }
        String software = c.texto("software");
        if (software != null) {
            PageParam pg = new PageParam();
            pg.setPageNo(1);
            pg.setPageSize(1);
            List<AtivoVOs.SoftwareResp> s = ativoService.softwares(software, pg).getList();
            if (s.isEmpty()) {
                return new FiltroAtivos(req, obs, sistemas,
                        Map.of("total", 0, "observacao", "nenhum software com '" + software + "' no catálogo"));
            }
            req.setSoftwareId(s.get(0).getId());
            obs.put("software", s.get(0).getNome());
        }
        return new FiltroAtivos(req, obs, sistemas, null);
    }

    /**
     * Unidade pelo nome em Unidades e endereços (o que a coluna Unidade mostra), sem diferença de acento e caixa.
     * Devolve o par departamento → nome, ou a resposta pronta quando não acha ou há várias parecidas.
     */
    private Object escolherUnidade(String unidade) {
        String q = semAcento(unidade);
        List<Map.Entry<Long, String>> achadas = ativoService.unidadesPorDept().entrySet().stream()
                .filter(e -> semAcento(e.getValue()).contains(q)).toList();
        if (achadas.isEmpty()) {
            return Map.of("total", 0, "observacao", "nenhuma unidade com '" + unidade + "'");
        }
        Optional<Map.Entry<Long, String>> exata = achadas.stream().filter(e -> semAcento(e.getValue()).equals(q)).findFirst();
        if (exata.isPresent()) {
            return exata.get();
        }
        if (achadas.size() > 1) {
            return Map.of("total", 0, "observacao", "várias unidades têm esse nome: peça para a pessoa escolher",
                    "unidades", achadas.stream().map(Map.Entry::getValue).limit(20).toList());
        }
        return achadas.get(0);
    }

    private Object buscarAtivos(Contexto c) {
        FiltroAtivos f = filtroAtivos(c);
        if (f.erro() != null) {
            return f.erro();
        }
        AtivoVOs.PaginaReq req = f.req();
        req.setPageNo(1);
        req.setPageSize(c.limite(20, 50));
        if (f.sistemas() != null && f.sistemas().size() > 1) {
            return porVariosSistemas(req, f.sistemas(), f.obs());
        }
        PageResult<AtivoVOs.Resp> p = ativoService.pagina(req);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("total", p.getTotal());
        if (!f.obs().isEmpty()) {
            r.put("filtros_resolvidos", f.obs());
        }
        r.put("ativos", p.getList().stream().map(FerramentasInternas::ativoResumo).toList());
        return r;
    }

    /** "Windows 10" casa com vários nomes (Pro, Enterprise...): soma as buscas, com os outros filtros (unidade etc.). */
    private Object porVariosSistemas(AtivoVOs.PaginaReq req, List<String> nomes, Map<String, Object> obs) {
        long total = 0;
        List<Map<String, Object>> ativos = new ArrayList<>();
        Map<String, Long> porSistema = new LinkedHashMap<>();
        for (String n : nomes) {
            req.setSistema(n);
            PageResult<AtivoVOs.Resp> p = ativoService.pagina(req);
            total += p.getTotal();
            porSistema.put(n, p.getTotal());
            p.getList().stream().limit(Math.max(0, req.getPageSize() - ativos.size())).forEach(a -> ativos.add(ativoResumo(a)));
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("total", total);
        if (!obs.isEmpty()) {
            r.put("filtros_resolvidos", obs);
        }
        r.put("por_sistema", porSistema);
        r.put("ativos", ativos);
        return r;
    }

    private static Map<String, Object> ativoResumo(AtivoVOs.Resp a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("nome", a.getNome());
        m.put("tipo", a.getTipo());
        m.put("situacao", a.getSituacao());
        putSe(m, "patrimonio", a.getPatrimonio());
        putSe(m, "sistema", a.getSoNome());
        if (Boolean.TRUE.equals(a.getSoSemSuporte())) {
            m.put("sistema_sem_suporte", true);
        }
        putSe(m, "fabricante_modelo", juntar(a.getFabricante(), a.getModelo()));
        putSe(m, "memoria_gb", a.getMemoriaMb() == null ? null : Math.round(a.getMemoriaMb() / 1024.0));
        if (a.getDiscoTotalMb() != null && a.getDiscoTotalMb() > 0 && a.getDiscoLivreMb() != null) {
            m.put("disco", Math.round(a.getDiscoTotalMb() / 1024.0) + " GB, " + Math.round(100.0 * a.getDiscoLivreMb() / a.getDiscoTotalMb()) + "% livre");
        }
        putSe(m, "disco_tipo", a.getDiscoTipo());
        putSe(m, "pessoa", a.getUsuarioNome() != null ? a.getUsuarioNome() : a.getUsuarioLogin());
        putSe(m, "unidade", a.getDeptNome());
        putSe(m, "ip", a.getIp());
        putSe(m, "paginas_impressas", a.getPaginas());
        putSe(m, "localizacao", a.getLocalizacao());
        if (Set.of("ocs", "glpi_agent").contains(a.getOrigem())) {
            m.put("antivirus", a.getAntivirus());
            putSe(m, "ultimo_contato", quando(a.getUltimoContato()));
            if (Boolean.TRUE.equals(a.getSemContato())) {
                m.put("sem_comunicacao", true);
            }
        }
        return m;
    }

    private Object detalharAtivo(Contexto c) {
        Integer id = c.inteiro("id");
        Long ativoId = id == null ? null : id.longValue();
        if (ativoId == null && c.texto("nome") != null) {
            List<AtivoDO> l = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().apply("lower(nome) = {0}", c.texto("nome").toLowerCase(Locale.ROOT)));
            if (l.isEmpty()) {
                l = cmdbAtivoMapper.selectList(new LambdaQueryWrapperX<AtivoDO>().likeIfPresent(AtivoDO::getNome, c.texto("nome")).last("LIMIT 5"));
            }
            if (l.isEmpty()) {
                return Map.of("erro", "nenhum ativo com esse nome");
            }
            if (l.size() > 1) {
                return Map.of("varios", l.stream().map(a -> Map.of("id", a.getId(), "nome", a.getNome())).toList(),
                        "observacao", "mais de um ativo com esse nome; pergunte qual ou use o id");
            }
            ativoId = l.get(0).getId();
        }
        if (ativoId == null) {
            return Map.of("erro", "informe o id ou o nome do ativo");
        }
        AtivoVOs.Detalhe d = ativoService.detalhe(ativoId);
        Map<String, Object> r = new LinkedHashMap<>(ativoResumo(d.getAtivo()));
        putSe(r, "numero_serie", d.getAtivo().getNumeroSerie());
        putSe(r, "processador", d.getAtivo().getCpu());
        putSe(r, "mac", d.getAtivo().getMac());
        putSe(r, "dominio", d.getAtivo().getDominio());
        putSe(r, "primeiro_inventario", quando(d.getAtivo().getPrimeiroInventario()));
        putSe(r, "observacao", d.getAtivo().getObservacao());
        r.put("pecas", d.getComponentes().stream().collect(Collectors.groupingBy(AtivoVOs.Componente::getTipo, LinkedHashMap::new,
                Collectors.mapping(AtivoVOs.Componente::getDescricao, Collectors.toList()))));
        r.put("softwares_total", d.getSoftwares().size());
        r.put("softwares", d.getSoftwares().stream().limit(120).map(s -> s.getVersao() == null || s.getVersao().isEmpty()
                ? s.getNome() : s.getNome() + " " + s.getVersao()).toList());
        r.put("alertas_abertos", alertaInventarioService.doAtivo(ativoId).stream().map(AlertaVOs.Resp::getTitulo).toList());
        r.put("chamados", d.getChamados().stream().map(x -> Map.of("numero", x.getChamadoId(), "titulo", x.getTitulo())).toList());
        return r;
    }

    private Object higieneAd(Contexto c) {
        HigieneAdService.Resultado r = higieneAdService.resultado(Optional.ofNullable(c.inteiro("dias_sem_login")).orElse(90),
                Optional.ofNullable(c.inteiro("dias_senha")).orElse(180));
        Map<String, Object> m = new LinkedHashMap<>();
        if (!r.isAdLigado()) {
            return Map.of("observacao", "o login pelo AD está desligado");
        }
        m.put("ultima_varredura", quando(r.getUltimaVarredura()));
        m.put("contas", r.getContas());
        m.put("ativas", r.getAtivas());
        m.put("achados", r.getContagens());
        String achado = c.texto("achado");
        m.put("contas_com_achado", r.getTodas().stream().filter(x -> achado == null || x.getAchados().contains(achado))
                .limit(c.limite(30, 100)).map(x -> {
                    Map<String, Object> y = new LinkedHashMap<>();
                    y.put("login", x.getLogin());
                    putSe(y, "nome", x.getNome());
                    y.put("achados", x.getAchados());
                    putSe(y, "ultimo_login", quando(x.getUltimoLogin()));
                    putSe(y, "senha_trocada_em", quando(x.getSenhaTrocadaEm()));
                    putSe(y, "grupos_de_administradores", x.getGruposPrivilegiados());
                    putSe(y, "pessoa_no_coti", x.getPessoa());
                    return y;
                }).toList());
        return m;
    }

    private Object softwaresDesatualizados(Contexto c) {
        Long deptId = null;
        Map<String, Object> r = new LinkedHashMap<>();
        String unidade = c.texto("unidade");
        if (unidade != null) {
            Object escolha = escolherUnidade(unidade);
            if (!(escolha instanceof Map.Entry<?, ?> u)) {
                return escolha;
            }
            deptId = (Long) u.getKey();
            r.put("unidade", u.getValue() + " (com os subsetores)");
        }
        var res = softwareDesatualizadoService.resultado(deptId, null);
        String regra = c.texto("regra");
        String q = regra == null ? null : semAcento(regra);
        var regras = res.getRegras().stream().filter(g -> q == null || semAcento(g.getNome()).contains(q)).toList();
        if (regras.isEmpty()) {
            return Map.of("total", 0, "observacao", "nenhuma regra com '" + regra + "'",
                    "regras", res.getRegras().stream().map(g -> g.getNome()).toList());
        }
        Set<Long> ids = regras.stream().map(g -> g.getId()).collect(java.util.stream.Collectors.toSet());
        r.put("computadores_em_uso", res.getComputadores());
        r.put("computadores_com_problema", res.getComputadoresComProblema());
        r.put("regras", regras.stream().map(g -> {
            Map<String, Object> y = new LinkedHashMap<>();
            y.put("nome", g.getNome());
            y.put("tipo", g.getTipo());
            putSe(y, "referencia", g.getReferencia());
            putSe(y, "motivo", g.getMotivo());
            y.put("ligada", g.getAtivo());
            y.put("computadores_com_o_software", g.getInstalacoes());
            y.put("com_problema", g.getProblemas());
            return y;
        }).toList());
        var itens = res.getItens().stream().filter(i -> ids.contains(i.getRegraId())).toList();
        r.put("total_problemas", itens.size());
        r.put("computadores", itens.stream().limit(c.limite(30, 100)).map(i -> {
            Map<String, Object> y = new LinkedHashMap<>();
            y.put("computador", i.getAtivo());
            putSe(y, "unidade", i.getUnidade());
            putSe(y, "usuario", i.getUsuario());
            y.put("regra", i.getRegra());
            putSe(y, "versao", i.getVersao());
            y.put("situacao", i.getSituacao());
            putSe(y, "referencia", i.getReferencia());
            return y;
        }).toList());
        return r;
    }

    private Object planoRenovacao(Contexto c) {
        Long deptId = null;
        String unidade = c.texto("unidade");
        Map<String, Object> r = new LinkedHashMap<>();
        if (unidade != null) {
            Object escolha = escolherUnidade(unidade);
            if (!(escolha instanceof Map.Entry<?, ?> u)) {
                return escolha;
            }
            deptId = (Long) u.getKey();
            r.put("unidade", u.getValue() + " (com os subsetores)");
        }
        RenovacaoInventarioService.Resultado p = renovacaoInventarioService.planejar(deptId);
        r.put("computadores_em_uso", p.getComputadores());
        r.put("substituir", p.getSubstituir());
        r.put("melhorar", Map.of("total", p.getMelhorar(), "trocar_hd_por_ssd", p.getSsd(), "aumentar_memoria", p.getMemoria(),
                "atualizar_sistema", p.getSistema()));
        r.put("no_estoque_da_gti", Map.of("computadores", p.getEstoqueComputadores(), "ssd", p.getEstoqueSsd(),
                "memorias", p.getEstoqueMemoria()));
        r.put("regras", "substituir: até 4 GB de memória, ou sistema sem suporte com menos de 8 GB; melhorar: só HD, menos de 8 GB,"
                + " sistema sem suporte. Só dados do agente (não considera a idade da máquina).");
        if (deptId == null) {
            r.put("por_unidade", p.getPorUnidade().stream().limit(25).map(u -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("unidade", u.getUnidade());
                m.put("em_uso", u.getComputadores());
                m.put("substituir", u.getSubstituir());
                m.put("ssd", u.getSsd());
                m.put("memoria", u.getMemoria());
                m.put("sistema", u.getSistema());
                return m;
            }).toList());
        }
        r.put("exemplos", p.getMaquinas().stream().limit(c.limite(15, 50)).map(m -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("maquina", m.getNome());
            putSe(x, "patrimonio", m.getPatrimonio());
            x.put("unidade", m.getUnidade());
            x.put("acao", m.getAcao());
            x.put("motivos", m.getMotivos());
            return x;
        }).toList());
        return r;
    }

    private Object resumoInventario(Contexto c) {
        String campo = Optional.ofNullable(c.texto("agrupar_por")).orElse("tipo");
        Function<AtivoDO, Object> chave = switch (campo) {
            case "sistema" -> AtivoDO::getSoNome;
            case "fabricante" -> AtivoDO::getFabricante;
            case "modelo" -> AtivoDO::getModelo;
            case "antivirus" -> AtivoDO::getAntivirus;
            case "disco" -> AtivoDO::getDiscoTipo;
            case "situacao" -> AtivoDO::getSituacao;
            case "unidade" -> AtivoDO::getDeptId;
            case "origem" -> AtivoDO::getOrigem;
            default -> AtivoDO::getTipo;
        };
        // os mesmos filtros de buscar_ativos (tipo, disco, sistema, antivírus, unidade...); sem filtro = todos os não baixados.
        // A consulta passa pelo escopo de unidade de quem pergunta.
        FiltroAtivos f = filtroAtivos(c);
        if (f.erro() != null) {
            return f.erro();
        }
        List<String> sistemas = f.sistemas();
        List<AtivoDO> ativos = ativoService.filtrar(f.req()).stream()
                .filter(a -> sistemas == null || sistemas.contains(a.getSoNome())).toList();
        // por unidade: o nome em Unidades e endereços, com os subsetores somados na unidade "mãe"
        Map<Long, String> nomesUn = "unidade".equals(campo)
                ? ativoService.nomesUnidade(ativos.stream().map(AtivoDO::getDeptId).filter(Objects::nonNull).collect(Collectors.toSet()))
                : Map.of();
        Function<AtivoDO, String> rotulo = "unidade".equals(campo)
                ? a -> a.getDeptId() == null ? "(sem unidade)" : nomesUn.getOrDefault(a.getDeptId(), "(sem unidade)")
                : a -> Optional.ofNullable(chave.apply(a)).map(String::valueOf).orElse("(sem informação)");
        Map<String, Long> grupos = ativos.stream().collect(Collectors.groupingBy(rotulo, Collectors.counting()));
        Map<String, Long> ordenado = new LinkedHashMap<>();
        grupos.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(60)
                .forEach(e -> ordenado.put(e.getKey(), e.getValue()));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("total", ativos.size());
        if (!f.obs().isEmpty()) {
            r.put("filtros_resolvidos", f.obs());
        }
        r.put("agrupado_por", campo);
        if (grupos.size() > ordenado.size()) {
            r.put("observacao", "mostrando os " + ordenado.size() + " maiores de " + grupos.size() + " grupos");
        }
        r.put("grupos", ordenado);
        r.put("alertas", ativoService.contagens());
        return r;
    }

    private Object buscarSoftwares(Contexto c) {
        PageParam pg = new PageParam();
        pg.setPageNo(1);
        pg.setPageSize(c.limite(20, 50));
        PageResult<AtivoVOs.SoftwareResp> p = ativoService.softwares(c.texto("busca"), pg);
        Map<Long, List<String>> licencas = licencaInventarioService.licencasDosSoftwares(p.getList().stream().map(AtivoVOs.SoftwareResp::getId).toList());
        return Map.of("total", p.getTotal(), "softwares", p.getList().stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nome", s.getNome());
            putSe(m, "editora", s.getEditora());
            m.put("maquinas", s.getInstalacoes());
            m.put("versoes", s.getVersoes());
            putSe(m, "licencas", licencas.get(s.getId()));
            return m;
        }).toList());
    }

    private Object alertas(Contexto c) {
        AlertaVOs.PaginaReq req = new AlertaVOs.PaginaReq();
        req.setPageNo(1);
        req.setPageSize(c.limite(20, 50));
        req.setRegra(c.texto("regra"));
        req.setSituacao(c.texto("situacao"));
        PageResult<AlertaVOs.Resp> p = alertaInventarioService.pagina(req);
        return Map.of("total", p.getTotal(), "alertas", p.getList().stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("regra", a.getRegraNome());
            m.put("titulo", a.getTitulo());
            putSe(m, "detalhe", a.getDetalhe());
            putSe(m, "unidade", a.getDeptNome());
            m.put("desde", quando(a.getInicio()));
            putSe(m, "encerrado_em", quando(a.getFim()));
            putSe(m, "chamado", a.getChamadoId());
            return m;
        }).toList());
    }

    private Object inconsistencias(Contexto c) {
        ConsistenciaInventarioService.Resultado r = consistenciaInventarioService.verificar();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ativos_verificados", r.getAtivos());
        m.put("unidade_errada", r.getUnidadeErrada());
        m.put("sem_faixa_de_ip", r.getSemFaixa());
        m.put("usuario_errado", r.getUsuarioErrado());
        m.put("exemplos", r.getItens().stream().limit(c.limite(30, 60)).map(i -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("ativo", i.getNome());
            x.put("campo", i.getTipo());
            x.put("atual", i.getAtual() == null ? "(vazio)" : i.getAtual());
            x.put("correto", i.getCorreto() == null ? "(vazio)" : i.getCorreto());
            x.put("motivo", i.getMotivo());
            putSe(x, "ips", i.getIps());
            return x;
        }).toList());
        m.put("redes_sem_faixa", r.getRedesSemFaixa());
        // máquinas que aparecem sem unidade ("—") e unidades onde máquina nova não entra sozinha
        m.put("setores_fora_de_unidade", r.getSetoresForaDeUnidade());
        m.put("unidades_sem_faixa", r.getUnidadesSemFaixa());
        m.put("computadores_sem_patrimonio", r.getSemPatrimonio());
        m.put("exemplos_sem_patrimonio", r.getExemplosSemPatrimonio());
        m.put("patrimonios_repetidos", r.getPatrimoniosRepetidos());
        return m;
    }

    private Object corrigirInventario(Contexto c) {
        if (!Boolean.TRUE.equals(c.args().get("confirmado")) && !"true".equals(String.valueOf(c.args().get("confirmado")))) {
            return Map.of("erro", "não corrigido: mostre o que vai mudar e peça a confirmação da pessoa antes (confirmado=true)");
        }
        String t = c.texto("tipos");
        List<String> tipos = t == null ? List.of() : Arrays.stream(t.split("[,; ]+")).map(String::trim)
                .filter(x -> x.equals("unidade") || x.equals("usuario")).toList();
        Map<String, Integer> r = consistenciaInventarioService.corrigir(tipos, c.userId());
        return Map.of("corrigidos", r, "observacao", "cada mudança ficou no histórico do ativo");
    }

    private Object licencas(Contexto c) {
        GovernancaVOs.Filtro f = new GovernancaVOs.Filtro();
        f.setPageNo(1);
        f.setPageSize(c.limite(20, 50));
        f.setBusca(c.texto("busca"));
        PageResult<GovernancaVOs.Licenca> p = licencaService.pagina(f);
        Map<Long, Long> instalacoes = licencaInventarioService.instalacoesPorLicenca();
        return Map.of("total", p.getTotal(), "licencas", p.getList().stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("software", juntar(l.getSoftware(), l.getNome()));
            putSe(m, "tipo", l.getTipo());
            m.put("compradas", l.getQuantidade() != null && l.getQuantidade() < 0 ? "ilimitada" : l.getQuantidade());
            m.put("usos_registrados", l.getEmUso());
            m.put("instalacoes_encontradas", instalacoes.getOrDefault(l.getId(), 0L));
            putSe(m, "expira", l.getExpira() == null ? null : l.getExpira().toString());
            m.put("situacao", l.getSituacaoRotulo());
            return m;
        }).toList());
    }

    private Object rede(Contexto c) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("subredes", redeService.subredes().stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("subrede", x.getSubrede());
            putSe(m, "mascara", x.getMascara());
            m.put("equipamentos", x.getDispositivos());
            m.put("desconhecidos", x.getDesconhecidos());
            putSe(m, "varrida_por", x.getVarredores());
            putSe(m, "ultima_varredura", quando(x.getUltimaVarredura()));
            return m;
        }).toList());
        if (c.texto("subrede") != null || c.texto("busca") != null || c.texto("situacao") != null) {
            RedeVOs.PaginaReq req = new RedeVOs.PaginaReq();
            req.setPageNo(1);
            req.setPageSize(c.limite(30, 80));
            req.setSubrede(c.texto("subrede"));
            req.setSituacao(c.texto("situacao"));
            req.setBusca(c.texto("busca"));
            PageResult<RedeVOs.Dispositivo> p = redeService.pagina(req);
            r.put("total", p.getTotal());
            r.put("equipamentos", p.getList().stream().map(d -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("ip", d.getIp());
                m.put("mac", d.getMac());
                putSe(m, "nome", d.getNome());
                putSe(m, "ativo", d.getAtivoNome());
                if (Boolean.TRUE.equals(d.getIgnorado())) {
                    m.put("ignorado", true);
                }
                putSe(m, "observacao", d.getObservacao());
                m.put("ultima_vez", quando(d.getUltimaVez()));
                return m;
            }).toList());
        }
        return r;
    }

    private Object pacotes(Contexto c) {
        String nome = c.texto("pacote");
        List<PacoteVOs.Pacote> l = pacoteService.listar().stream()
                .filter(x -> nome == null || semAcento(x.getNome()).contains(semAcento(nome))).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("pacotes", l.stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nome", x.getNome());
            m.put("acao", x.getAcao());
            putSe(m, "comando", x.getComando());
            m.put("plataforma", x.getPlataforma());
            m.put("ativo", x.getAtivo());
            m.put("maquinas_por_situacao", x.getContagens());
            return m;
        }).toList());
        if (nome != null && l.size() == 1) {
            PacoteVOs.ImplantacoesReq req = new PacoteVOs.ImplantacoesReq();
            req.setPageNo(1);
            req.setPageSize(c.limite(30, 80));
            req.setPacoteId(l.get(0).getId());
            req.setSituacao(c.texto("situacao"));
            r.put("maquinas", pacoteService.implantacoes(req).getList().stream().map(i -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("maquina", i.getAtivoNome());
                m.put("situacao", i.getSituacao());
                putSe(m, "resposta_do_agente", i.getCodigo());
                putSe(m, "concluido_em", quando(i.getConcluidoEm()));
                return m;
            }).toList());
        }
        return r;
    }

    // ======================================================================================= Service Desk

    private Object buscarChamados(Contexto c) {
        ChamadoVOs.PaginaReq req = new ChamadoVOs.PaginaReq();
        req.setPageNo(1);
        req.setPageSize(c.limite(15, 40));
        req.setBusca(c.texto("busca"));
        if (c.texto("fila") != null) {
            req.setFila(c.texto("fila"));
        }
        PageResult<ChamadoVOs.Resp> p = chamadoService.pagina(req, c.userId());
        return Map.of("total", p.getTotal(), "chamados", p.getList().stream().map(FerramentasInternas::chamadoResumo).toList());
    }

    private static Map<String, Object> chamadoResumo(ChamadoVOs.Resp x) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("numero", x.getId());
        m.put("titulo", x.getTitulo());
        m.put("situacao", x.getStatusRotulo());
        putSe(m, "prioridade", x.getPrioridadeRotulo());
        putSe(m, "categoria", x.getCategoria());
        putSe(m, "unidade", x.getDept());
        m.put("aberto_em", quando(x.getAbertoEm()));
        putSe(m, "prazo_solucao", quando(x.getPrazoSolucao()));
        if (Boolean.TRUE.equals(x.getSlaVencido())) {
            m.put("sla_vencido", true);
        }
        m.put("solicitantes", x.getSolicitantes().stream().map(ChamadoVOs.Ator::getNome).toList());
        m.put("tecnicos", x.getTecnicos().stream().map(ChamadoVOs.Ator::getNome).toList());
        return m;
    }

    private Object detalharChamado(Contexto c) {
        Integer n = c.inteiro("numero");
        if (n == null) {
            return Map.of("erro", "informe o número do chamado");
        }
        Long id = n.longValue();
        // equipe técnica vê pelo escopo; os outros, só se participam do chamado
        ChamadoVOs.Resp x = permissionApi.hasAnyPermissions(c.userId(), "itsm:chamado:query")
                ? chamadoService.obter(id, c.userId()) : chamadoService.obterComoParticipante(id, c.userId());
        Map<String, Object> r = new LinkedHashMap<>(chamadoResumo(x));
        r.put("descricao", texto(x.getDescricao(), 2000));
        r.put("andamento", chamadoService.linhaDoTempo(id, c.userId()).stream().limit(30).map(i -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tipo", i.getTipo());
            putSe(m, "autor", i.getAutor());
            m.put("quando", quando(i.getCriadoEm()));
            if (Boolean.TRUE.equals(i.getPrivado())) {
                m.put("privado", true);
            }
            m.put("texto", texto(i.getConteudo(), 600));
            return m;
        }).toList());
        return r;
    }

    private Object meusChamados(Contexto c) {
        PageParam pg = new PageParam();
        pg.setPageNo(1);
        pg.setPageSize(15);
        boolean abertos = !Boolean.FALSE.equals(c.args().get("somente_abertos")) && !"false".equals(String.valueOf(c.args().get("somente_abertos")));
        PageResult<ChamadoVOs.Resp> p = chamadoService.meus(pg, c.userId(), abertos);
        return Map.of("total", p.getTotal(), "chamados", p.getList().stream().map(FerramentasInternas::chamadoResumo).toList());
    }

    private Object baseConhecimento(Contexto c) {
        String consulta = c.texto("consulta");
        if (consulta == null) {
            return Map.of("erro", "informe o assunto");
        }
        KbVOs.BuscaReq req = new KbVOs.BuscaReq();
        req.setQ(consulta);
        req.setPageSize(4);
        List<KbVOs.ArtigoResumo> l = kbService.buscar(req, c.userId(), false).getList();
        if (l.isEmpty()) {
            l = kbService.sugestoes(consulta, c.userId());
        }
        List<Map<String, Object>> artigos = new ArrayList<>();
        int i = 0;
        for (KbVOs.ArtigoResumo a : l) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("titulo", a.getTitulo());
            putSe(m, "categoria", a.getCategoria());
            if (i++ < 2) {
                m.put("texto", texto(kbService.ler(a.getId(), c.userId(), false).getConteudo(), 3500));
            } else {
                putSe(m, "resumo", a.getResumo());
            }
            artigos.add(m);
        }
        return Map.of("artigos", artigos);
    }

    private Object itil(Contexto c, boolean problema) {
        ItilVOs.PaginaReq req = new ItilVOs.PaginaReq();
        req.setPageNo(1);
        req.setPageSize(c.limite(15, 40));
        req.setBusca(c.texto("busca"));
        if (c.texto("fila") != null) {
            req.setFila(c.texto("fila"));
        }
        PageResult<ItilVOs.Resp> p = problema ? problemaService.pagina(req, c.userId()) : mudancaService.pagina(req, c.userId());
        return Map.of("total", p.getTotal(), problema ? "problemas" : "mudancas", p.getList().stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("numero", x.getId());
            m.put("titulo", x.getTitulo());
            m.put("situacao", x.getStatusRotulo());
            putSe(m, "tipo", x.getTipoRotulo());
            putSe(m, "prioridade", x.getPrioridadeRotulo());
            putSe(m, "unidade", x.getDept());
            m.put("aberto_em", quando(x.getAbertoEm()));
            putSe(m, "inicio_previsto", quando(x.getInicioPrevisto()));
            if (Boolean.TRUE.equals(x.getAtrasado())) {
                m.put("atrasado", true);
            }
            putSe(m, "chamados_ligados", x.getTotalChamados());
            putSe(m, "causas", x.getCausas() == null ? null : texto(x.getCausas(), 400));
            return m;
        }).toList());
    }

    private Object conversas(Contexto c) {
        AtendimentoVOs.FiltroConversa f = new AtendimentoVOs.FiltroConversa();
        f.setPageNo(1);
        f.setPageSize(c.limite(15, 40));
        f.setAba("todas");
        f.setBusca(c.texto("busca"));
        f.setStatus(switch (Optional.ofNullable(c.texto("situacao")).orElse("abertas")) {
            case "resolvidas" -> 1;
            case "pendentes" -> 2;
            default -> 0;
        });
        PageResult<AtendimentoVOs.ConversaResumo> p = conversaService.pagina(f, c.userId());
        return Map.of("total", p.getTotal(), "conversas", p.getList().stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("numero", x.getId());
            m.put("contato", x.getContato());
            putSe(m, "caixa", x.getCaixa());
            m.put("situacao", x.getStatusRotulo());
            putSe(m, "atendente", x.getAgente());
            putSe(m, "chamado", x.getChamadoId());
            putSe(m, "ultima_atividade", quando(x.getUltimaAtividadeEm()));
            putSe(m, "ultima_mensagem", x.getUltimaMensagem() == null ? null : texto(x.getUltimaMensagem(), 200));
            putSe(m, "nao_lidas", x.getNaoLidas());
            return m;
        }).toList());
    }

    // ======================================================================================= pessoas e operações

    private List<AdminUserDO> pessoas(String busca, int limite) {
        String b = busca.trim();
        return adminUserMapper.selectList(new LambdaQueryWrapperX<AdminUserDO>()
                .and(w -> w.apply("nickname ILIKE {0}", "%" + b + "%").or().apply("username ILIKE {0}", "%" + b + "%")
                        .or().apply("email ILIKE {0}", "%" + b + "%"))
                .orderByAsc(AdminUserDO::getNickname).last("LIMIT " + limite));
    }

    private Object buscarPessoas(Contexto c) {
        String busca = c.texto("busca");
        String unidade = c.texto("unidade");
        if (busca == null && unidade == null) {
            return Map.of("erro", "informe nome, login ou e-mail, ou a unidade");
        }
        int limite = c.limite(10, 30);
        Map<String, Object> res = new LinkedHashMap<>();
        List<AdminUserDO> l;
        if (unidade == null) {
            l = pessoas(busca, limite);
        } else {
            // quem está na unidade ou num subsetor dela (o subsetor de outra unidade fica com aquela)
            Object escolha = escolherUnidade(unidade);
            if (!(escolha instanceof Map.Entry<?, ?> u)) {
                return escolha;
            }
            Long deptUnidade = (Long) u.getKey();
            Set<Long> todos = deptMapper.selectList().stream().map(DeptDO::getId).collect(Collectors.toSet());
            Set<Long> daUnidade = unidadeRedeService.deptDaUnidade(todos).entrySet().stream()
                    .filter(e -> deptUnidade.equals(e.getValue())).map(Map.Entry::getKey).collect(Collectors.toSet());
            LambdaQueryWrapperX<AdminUserDO> q = new LambdaQueryWrapperX<AdminUserDO>().in(AdminUserDO::getDeptId, daUnidade)
                    .eq(AdminUserDO::getStatus, 0);
            if (busca != null) {
                String b = busca.trim();
                q.and(w -> w.apply("nickname ILIKE {0}", "%" + b + "%").or().apply("username ILIKE {0}", "%" + b + "%")
                        .or().apply("email ILIKE {0}", "%" + b + "%"));
            }
            res.put("unidade", u.getValue() + " (com os subsetores; só pessoas ativas)");
            res.put("total", adminUserMapper.selectCount(q));
            l = adminUserMapper.selectList(q.orderByAsc(AdminUserDO::getNickname).last("LIMIT " + limite));
        }
        Set<Long> depts = l.stream().map(AdminUserDO::getDeptId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> nomes = depts.isEmpty() ? Map.of() : deptMapper.selectByIds(depts).stream()
                .collect(Collectors.toMap(DeptDO::getId, DeptDO::getName));
        // unidade = o nome em Unidades e endereços (num subsetor, a unidade "mãe"); setor = o departamento, quando é outro
        Map<Long, String> unidades = unidadeRedeService.unidadeDe(depts);
        boolean veAtivos = permissionApi.hasAnyPermissions(c.userId(), "inventario:ativo:query");
        res.put("pessoas", l.stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nome", u.getNickname());
            m.put("login", u.getUsername());
            putSe(m, "email", u.getEmail());
            putSe(m, "celular", u.getMobile());
            String un = u.getDeptId() == null ? null : unidades.get(u.getDeptId());
            String setor = u.getDeptId() == null ? null : nomes.get(u.getDeptId());
            putSe(m, "unidade", un);
            if (setor != null && !setor.equals(un)) {
                m.put("setor", setor);
            }
            m.put("ativa", Integer.valueOf(0).equals(u.getStatus()));
            if (veAtivos) {
                m.put("maquinas", ativoService.doUsuario(u.getId()).stream().map(AtivoVOs.Resp::getNome).toList());
            }
            return m;
        }).toList());
        return res;
    }

    /** Passa pelo serviço da lista, que já esconde o celular restrito de quem não pode vê-lo. */
    private Object buscarEstoque(Contexto c) {
        EstoqueVOs.PaginaReq req = new EstoqueVOs.PaginaReq();
        req.setPageNo(1);
        Integer limite = c.inteiro("limite");
        req.setPageSize(Math.max(1, Math.min(50, limite == null ? 20 : limite)));
        req.setBusca(c.texto("busca"));
        req.setSituacao(c.texto("situacao"));
        req.setBaixo(Boolean.parseBoolean(String.valueOf(c.args().get("estoque_baixo"))) ? Boolean.TRUE : null);
        Integer dias = c.inteiro("garantia_dias");
        req.setGarantiaDias(dias != null && dias > 0 ? Math.min(dias, 3650) : null);
        String tipo = c.texto("tipo");
        if (tipo != null) {
            String q = semAcento(tipo);
            List<EstoqueVOs.Tipo> achados = estoqueService.tipos().stream().filter(t -> semAcento(t.getNome()).contains(q)).toList();
            if (achados.isEmpty()) {
                return Map.of("itens", List.of(), "aviso", "tipo não encontrado: " + tipo);
            }
            req.setTipoId(achados.get(0).getId());
        }
        var pagina = estoqueService.pagina(req);
        return Map.of("total", pagina.getTotal(), "itens", pagina.getList().stream().map(i -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tipo", i.getTipo());
            m.put("descricao", i.getDescricao());
            m.put("condicao", i.getCondicao());
            m.put("situacao", i.getSituacao());
            m.put("saldo", i.getQuantidade());
            m.put("estoque_baixo", i.getBaixo());
            m.put("identificador", i.getIdentificador());
            m.put("linha", i.getLinha());
            m.put("patrimonio", i.getPatrimonio());
            m.put("com_quem_esta", i.getResponsavel());
            m.put("destino", i.getDestino());
            m.put("usado_por", i.getUsadoPor());
            m.put("garantia_ate", i.getGarantiaAte() == null ? null : i.getGarantiaAte().toString());
            return m;
        }).toList());
    }

    private Object buscarContatos(Contexto c) {
        String busca = c.texto("busca"), unidade = c.texto("unidade");
        boolean soEmergencia = Boolean.parseBoolean(String.valueOf(c.args().get("so_emergencia")));
        if (busca == null && unidade == null && !soEmergencia) {
            return Map.of("erro", "informe a busca ou a unidade");
        }
        int limite = c.limite(15, 40);
        List<TelefoneVOs.Unidade> unidades = List.of();
        if (unidade != null) {
            String q = semAcento(unidade);
            unidades = telefoneService.unidades().stream().filter(u -> semAcento(u.getNome()).contains(q)).toList();
            if (unidades.isEmpty()) {
                return Map.of("total", 0, "observacao", "nenhuma unidade com '" + unidade + "' no nome");
            }
            if (unidades.size() > 5) {
                return Map.of("total", 0, "observacao", "várias unidades têm esse nome: peça para a pessoa escolher",
                        "unidades", unidades.stream().map(TelefoneVOs.Unidade::getNome).limit(20).toList());
            }
        }
        List<TelefoneVOs.Resp> achados = new ArrayList<>();
        if (unidades.isEmpty()) {
            achados.addAll(contatos(busca, null, soEmergencia, limite, c.userId()));
        }
        for (TelefoneVOs.Unidade u : unidades) {
            achados.addAll(contatos(busca, u.getId(), soEmergencia, limite, c.userId()));
        }
        // quem atende na emergência primeiro, mesmo vindo de mais de uma unidade
        achados.sort(Comparator.comparing((TelefoneVOs.Resp t) -> !Boolean.TRUE.equals(t.getEmergencia())));

        // a unidade fora é avisada mesmo sem contato cadastrado
        Set<String> fora = new LinkedHashSet<>();
        unidades.stream().filter(u -> Boolean.TRUE.equals(u.getLinkFora())).forEach(u -> fora.add(u.getNome()));
        achados.stream().filter(t -> Boolean.TRUE.equals(t.getLinkFora()) && t.getUnidade() != null).forEach(t -> fora.add(t.getUnidade()));

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("total", achados.size());
        if (!fora.isEmpty()) {
            r.put("aviso", "Link fora em " + String.join(", ", fora) + ": ramal e fixo podem não funcionar. Prefira o celular ou o WhatsApp.");
        }
        r.put("contatos", achados.stream().limit(limite).map(FerramentasInternas::contato).toList());
        return r;
    }

    private List<TelefoneVOs.Resp> contatos(String busca, Long unidadeId, boolean soEmergencia, int limite, Long userId) {
        TelefoneVOs.PaginaReq req = new TelefoneVOs.PaginaReq();
        req.setPageNo(1);
        req.setPageSize(limite);
        req.setBusca(busca);
        req.setUnidadeId(unidadeId);
        req.setEmergencia(soEmergencia ? Boolean.TRUE : null);
        return telefoneService.pagina(req, userId).getList();
    }

    private static Map<String, Object> contato(TelefoneVOs.Resp t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nome", t.getNome());
        putSe(m, "unidade", t.getUnidade());
        putSe(m, "setor", t.getSetor());
        if (Boolean.TRUE.equals(t.getEmergencia())) {
            m.put("emergencia", true);
        }
        if (Boolean.TRUE.equals(t.getLinkFora())) {
            m.put("link_fora", true);
        }
        putSe(m, "celular", t.getCelular());
        if (t.getCelular() != null && Boolean.TRUE.equals(t.getWhatsapp())) {
            String d = t.getCelular().replaceAll("\\D", "");
            m.put("whatsapp", "https://wa.me/" + (d.length() <= 11 ? "55" + d : d));
        }
        if (Boolean.TRUE.equals(t.getCelularOculto())) {
            m.put("celular_restrito", "existe, mas só a equipe de TI pode ver");
        }
        putSe(m, "ramal", t.getRamal());
        putSe(m, "telefone", t.getTelefone());
        putSe(m, "email", t.getEmail());
        putSe(m, "observacao", t.getObservacao());
        return m;
    }

    private Object links(Contexto c) {
        String filtro = Optional.ofNullable(c.texto("filtro")).orElse("todos");
        boolean porNome = !Set.of("todos", "down", "lento").contains(filtro);
        MonitorModuloVOs.ListaVO<MonitorModuloVOs.LinkVO> l = fonteLinks.listarLinks(null, porNome ? "todos" : filtro, 500);
        String q = semAcento(filtro);
        List<Map<String, Object>> links = l.getLista().stream()
                .filter(x -> !porNome || semAcento(x.getNome() + " " + x.getUnidade() + " " + x.getAlvo()).contains(q))
                .limit(c.limite(30, 80)).map(x -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("nome", x.getNome());
                    putSe(m, "unidade", x.getUnidade());
                    m.put("estado", x.getEstado());
                    putSe(m, "latencia_ms", x.getLatenciaMs());
                    putSe(m, "uptime_24h", x.getUptime24h());
                    putSe(m, "certificado_dias", x.getCertificadoDias());
                    return m;
                }).toList();
        return Map.of("contagens", l.getContagens(), "resumo", l.getResumo(), "links", links);
    }

    private Object monitores(Contexto c) {
        MonitorVOs.PaginaReq req = new MonitorVOs.PaginaReq();
        req.setPageNo(1);
        req.setPageSize(c.limite(20, 50));
        req.setBusca(c.texto("busca"));
        String situacao = c.texto("situacao");
        req.setSituacao(situacao == null || "todos".equals(situacao) ? null : situacao);
        String unidade = c.texto("unidade");
        if (unidade != null) {
            List<MonitorUnitDO> us = monitorUnitMapper.selectList().stream()
                    .filter(u -> semAcento(u.getName()).contains(semAcento(unidade))).toList();
            if (us.isEmpty()) {
                return Map.of("total", 0, "observacao", "nenhuma unidade com '" + unidade + "'");
            }
            req.setUnidadeId(us.get(0).getId());
        }
        PageResult<MonitorVOs.Resp> p = monitorService.pagina(req);
        List<Map<String, Object>> lista = p.getList().stream().map(m -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", m.getId());
            r.put("nome", m.getNome());
            r.put("tipo", m.getTipo());
            putSe(r, "alvo", m.getAlvo() == null ? null : m.getAlvo() + (m.getPorta() == null ? "" : ":" + m.getPorta()));
            putSe(r, "unidade", m.getUnidadeNome());
            if (!"servico".equals(m.getPapel())) {
                r.put("papel", m.getPapel());
            }
            r.put("estado", !Boolean.TRUE.equals(m.getAtivo()) ? "pausado" : Estados.nome(m.getEstado()));
            if (Boolean.TRUE.equals(m.getLento())) {
                r.put("lento", true);
            }
            putSe(r, "desde", quando(m.getEstadoDesde()));
            putSe(r, "resposta_ms", m.getUltimaLatenciaMs());
            putSe(r, "ultima_mensagem", m.getUltimaMsg());
            putSe(r, "disponibilidade_24h", m.getUptime24h());
            putSe(r, "disponibilidade_30d", m.getUptime30d());
            putSe(r, "certificado_dias", m.getCertDias());
            putSe(r, "chamado", m.getChamadoId());
            return r;
        }).toList();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("total", p.getTotal());
        res.put("contagens", monitorService.contagens());
        res.put("monitores", lista);
        if (p.getList().size() == 1) {
            MonitorDO m = monitorService.existente(p.getList().get(0).getId());
            res.put("mudancas_de_estado", monitorService.eventos(List.of(m), LocalDateTime.now().minusDays(30), 15).stream().map(e -> {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("quando", quando(e.getMomento()));
                x.put("estado", Estados.nome(e.getEstado()));
                putSe(x, "antes_por", e.getDuracaoAnteriorS() == null ? null : MonitorService.duracao(e.getDuracaoAnteriorS()));
                putSe(x, "mensagem", e.getMsg());
                return x;
            }).toList());
        }
        return res;
    }

    // ======================================================================================= logs

    private static final String GUIA_LOGS = "Fluxos: firewall (FortiGate: hostname, srcip, dstip, action "
            + "[passthrough|blocked], catdesc, subtype [webfilter|virus|ips|forward], user), contas (eventos do Windows "
            + "dos controladores de domínio: event_id 4624 logon, 4625 falha de logon, 4740 conta bloqueada, 4720 "
            + "criada, 4726 excluída, 4738 modificada, 4723/4724 senha, 4728/4729/4732/4733 grupos; campos usuario, "
            + "computador, ip_origem, acao), arquivos (servidor de arquivos: acao \"Arquivo apagado\", usuario, objeto, "
            + "compartilhamento) e maquinas (erros e serviços do Windows e Syslog dos servidores; nivel 0-3 = erro). "
            + "Contas de computador terminam em $ (exclua com -usuario:*$ para contar pessoas). Ponha na consulta "
            + "TODOS os critérios da pergunta (o que aconteceu E onde E quem). Exemplos: arquivos apagados na Saúde = "
            + "acao:\"Arquivo apagado\" AND compartilhamento:*SAUDE* ; sites bloqueados de um IP = action:blocked AND "
            + "srcip:172.21.1.220 ; falhas de logon de pessoas = event_id:4625 AND -usuario:*$. Os logs não têm a "
            + "unidade: para uma unidade (ex.: UBS Vila Xavier), primeiro busque as máquinas dela no inventário "
            + "(buscar_ativos com unidade) para saber a rede e filtre por ela (srcip:10.0.15.* no firewall, "
            + "ip_origem:10.0.15.* em contas). O ranking por srcip/ip_origem já traz máquina, pessoa e unidade de cada IP: "
            + "use esses dados como vieram, sem cruzar de novo. Banda (consumo, download, tráfego em GB) só no firewall "
            + "e com medir=bytes: some os logs de sessão (type:traffic), que trazem os bytes da sessão inteira; o "
            + "webfilter registra o acesso, não o consumo. Internet = type:traffic AND dstintfrole:wan; de um site ou "
            + "serviço = type:traffic AND hostname:*netflix* (ou catdesc:\"Streaming Media and Download\"). "
            + "Acessos (quantas vezes) continuam sendo subtype:webfilter.";
    private static final Map.Entry<String, Object> P_MEDIR = p("medir", "string", "quantidade (padrão: conta mensagens) | "
            + "bytes (soma a banda, enviados + recebidos, dos logs do firewall) | sentbyte (só enviados) | rcvdbyte (só recebidos)");
    private static final Map.Entry<String, Object> P_CONSULTA = p("consulta", "string", "Linguagem do Graylog: "
            + "campo:valor, campo:\"com espaço\", campo:abc* (curinga), campo:<=3, -campo:valor (excluir), AND, OR, "
            + "parênteses e texto livre. Ex.: event_id:4740 ; hostname:*youtube* AND action:blocked ; "
            + "event_id:4625 AND usuario:joao.silva. Vazio = tudo do fluxo");
    private static final Map.Entry<String, Object> P_FLUXO = p("fluxo", "string", "firewall | contas | maquinas | arquivos (vazio = todos)");
    private static final Map.Entry<String, Object> P_PERIODO = p("periodo", "string",
            "hoje (desde a meia-noite) | ontem | 5m | 15m | 30m | 1h | 4h | 12h | 1d (últimas 24 h, padrão) | 2d | 7d | 30d "
                    + "| tudo. \"Hoje\" é hoje, não as últimas 24 h. Para datas exatas use de/ate (AAAA-MM-DD)");
    private static final Map.Entry<String, Object> P_DE = p("de", "string", "Início exato (AAAA-MM-DD ou AAAA-MM-DDTHH:MM); substitui o período");
    private static final Map.Entry<String, Object> P_ATE = p("ate", "string", "Fim exato (padrão: agora)");
    private static final DateTimeFormatter DATA_HORA_SEG = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private LogsVOs.Filtro filtroLogs(Contexto c) {
        LogsVOs.Filtro f = new LogsVOs.Filtro();
        f.setConsulta(c.texto("consulta"));
        f.setFluxo(c.texto("fluxo"));
        f.setPeriodo(c.texto("periodo") == null ? "1d" : c.texto("periodo"));
        f.setDe(dataHora(c.texto("de")));
        f.setAte(dataHora(c.texto("ate")));
        return f;
    }

    /** "2026-10-27" ou "2026-10-27T08:00" (horário local) */
    private static LocalDateTime dataHora(String s) {
        if (s == null) {
            return null;
        }
        try {
            return s.length() <= 10 ? java.time.LocalDate.parse(s).atStartOfDay() : LocalDateTime.parse(s.length() == 16 ? s + ":00" : s);
        } catch (java.time.format.DateTimeParseException e) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400, "data inválida: " + s + " (use AAAA-MM-DD ou AAAA-MM-DDTHH:MM)");
        }
    }

    private static Map<String, Object> periodoUsado(LogsVOs.Filtro f) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (f.getDe() != null) {
            m.put("de", DATA_HORA.format(f.getDe()));
            m.put("ate", f.getAte() == null ? "agora" : DATA_HORA.format(f.getAte()));
        } else {
            m.put("periodo", f.getPeriodo());
        }
        return m;
    }

    private Object buscarLogs(Contexto c) {
        LogsVOs.MensagensReq req = new LogsVOs.MensagensReq();
        req.setFiltro(filtroLogs(c));
        req.setTamanho(c.limite(20, 60));
        LogsVOs.Mensagens r = consultaLogsService.mensagens(req);
        Map<String, Object> out = new LinkedHashMap<>(periodoUsado(req.getFiltro()));
        out.put("total", r.getTotal() > r.getLimiteTotal() ? "mais de " + r.getLimiteTotal() : r.getTotal());
        out.put("mensagens", r.getLista().stream().map(m -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("quando", DATA_HORA_SEG.format(m.getMomento()));
            x.put("fluxo", m.getFluxo());
            x.put("origem", m.getOrigem());
            x.put("nivel", m.getNivel());
            // os campos separados dizem mais que o texto bruto (o do FortiGate repete os campos)
            Map<String, Object> campos = new LinkedHashMap<>(m.getCampos() == null ? Map.of() : m.getCampos());
            campos.keySet().removeIf(k -> k.matches("(?i)devid|eventtime|tz|logid|vd|sessionid|poluuid|srcuuid|dstuuid|"
                    + "srcintfrole|dstintfrole|date|time|pid|msgid|SubjectLogonId|TargetLogonId|LogonGuid|ProcessId"));
            x.put("campos", campos);
            if (!Objects.equals(m.getFluxo(), "firewall")) {
                x.put("mensagem", texto(m.getMensagem(), 300));
            }
            return x;
        }).toList());
        return out;
    }

    private Object contarLogs(Contexto c) {
        LogsVOs.ContagemReq req = new LogsVOs.ContagemReq();
        req.setFiltro(filtroLogs(c));
        req.setDistinto(c.texto("distinto"));
        req.setSoma(soma(c));
        sessoesDeBanda(req.getFiltro(), req.getSoma());
        LogsVOs.Contagem r = consultaLogsService.contagem(req);
        Map<String, Object> out = new LinkedHashMap<>(periodoUsado(req.getFiltro()));
        if (req.getSoma() != null) {
            out.put("consulta_usada", req.getFiltro().getConsulta());
            out.put("banda_" + req.getSoma(), bytes(r.getValor()));
            out.put("bytes", r.getValor());
            // sem bytes no período anterior não há com o que comparar (o log de sessão pode não estar ligado ainda)
            if (r.getAnterior() != null && r.getAnterior() > 0) {
                out.put("periodo_anterior_mesmo_tamanho", bytes(r.getAnterior()));
            }
            return out;
        }
        out.put(req.getDistinto() == null ? "mensagens" : "valores_distintos_de_" + req.getDistinto(), r.getValor());
        if (r.getAnterior() != null) {
            out.put("periodo_anterior_mesmo_tamanho", r.getAnterior());
        }
        return out;
    }

    private Object rankingLogs(Contexto c) {
        String campo = c.texto("campo");
        if (campo == null) {
            return Map.of("erro", "informe o campo do ranking");
        }
        LogsVOs.RankingReq req = new LogsVOs.RankingReq();
        req.setFiltro(filtroLogs(c));
        req.setCampo(campo);
        req.setLimite(c.limite(10, 50));
        req.setSoma(soma(c));
        sessoesDeBanda(req.getFiltro(), req.getSoma());
        LogsVOs.Ranking r = consultaLogsService.ranking(req);
        boolean banda = req.getSoma() != null;
        Map<String, Object> out = new LinkedHashMap<>(periodoUsado(req.getFiltro()));
        out.put("campo", campo);
        if (banda) {
            out.put("consulta_usada", req.getFiltro().getConsulta());
            out.put("medida", "banda (" + req.getSoma() + ")");
            out.put("banda_total", bytes(r.getTotal()));
        } else {
            out.put("mensagens_com_o_campo", r.getTotal());
        }
        Map<String, AtivoVOs.Resp> donos = CAMPOS_IP.contains(campo) && permissionApi.hasAnyPermissions(c.userId(), "inventario:ativo:query")
                ? donosDosIps(r.getItens().stream().map(LogsVOs.Item::getValor).toList()) : Map.of();
        out.put("itens", r.getItens().stream().map(i -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("valor", i.getValor());
            if (banda) {
                m.put("banda", bytes(i.getTotal()));
                m.put("sessoes", i.getMensagens());
                if (r.getTotal() > 0) {
                    m.put("percentual", Math.round(i.getTotal() * 1000.0 / r.getTotal()) / 10.0);
                }
            } else {
                m.put("quantidade", i.getTotal());
            }
            AtivoVOs.Resp a = donos.get(i.getValor());
            if (a != null) {  // o cruzamento vem pronto: o modelo erra quando junta as listas sozinho
                m.put("maquina", a.getNome());
                putSe(m, "pessoa", a.getUsuarioNome() != null ? a.getUsuarioNome() : a.getUsuarioLogin());
                putSe(m, "unidade", a.getDeptNome());
            }
            return m;
        }).toList());
        if (!donos.isEmpty()) {
            out.put("observacao", "máquina, pessoa e unidade vêm do inventário atual (quem usa a máquina com esse IP hoje)");
        }
        return out;
    }

    private static final Set<String> CAMPOS_IP = Set.of("srcip", "dstip", "ip", "ip_origem");

    /** medir: bytes | sentbyte | rcvdbyte; quantidade (ou vazio) = contar mensagens */
    private static String soma(Contexto c) {
        String m = c.texto("medir");
        return m == null || m.equalsIgnoreCase("quantidade") ? null
                : m.equalsIgnoreCase("banda") ? ConsultaLogsService.BYTES : m.strip();
    }

    /**
     * Banda vem dos logs de sessão (type:traffic, com os bytes da sessão inteira); o webfilter também traz bytes,
     * parciais, e somar os dois contaria o mesmo acesso duas vezes. Se a consulta não escolheu o tipo, escolhe aqui.
     */
    static void sessoesDeBanda(LogsVOs.Filtro f, String soma) {
        if (soma == null) {
            return;
        }
        String q = f.getConsulta() == null ? "" : f.getConsulta();
        if (!q.matches("(?s).*\\b(sub)?type:.*")) {
            f.setConsulta(q.isBlank() ? "type:traffic" : "type:traffic AND (" + q + ")");
        }
        if (f.getFluxo() == null) {
            f.setFluxo("firewall");
        }
    }

    /** 1536 → "1,5 KB" (base 1024, como o FortiGate mostra) */
    static String bytes(long n) {
        String[] u = {"B", "KB", "MB", "GB", "TB", "PB"};
        double v = n;
        int i = 0;
        while (v >= 1024 && i < u.length - 1) {
            v /= 1024;
            i++;
        }
        return String.format(new java.util.Locale("pt", "BR"), i == 0 ? "%.0f %s" : "%.1f %s", v, u[i]);
    }

    private Map<String, AtivoVOs.Resp> donosDosIps(List<String> ips) {
        Map<String, AtivoVOs.Resp> m = new HashMap<>();
        for (AtivoVOs.Resp a : ativoService.dosIps(ips)) {
            m.putIfAbsent(a.getIp(), a);
        }
        return m;
    }

    private Object paineisLogs() {
        return painelLogsService.listar().stream().map(p -> Map.of("painel", p.getNome(), "quadros",
                p.getWidgets().stream().map(w -> {
                    Map<String, Object> q = new LinkedHashMap<>();
                    for (String k : List.of("titulo", "tipo", "fluxo", "consulta", "campo", "distinto", "periodo")) {
                        Object v = w.get(k);
                        if (v != null && !v.toString().isBlank()) {
                            q.put(k, v);
                        }
                    }
                    return q;
                }).toList())).toList();
    }

    // ======================================================================================= apoio

    private static void putSe(Map<String, Object> m, String k, Object v) {
        if (v != null && !(v instanceof String s && s.isBlank()) && !(v instanceof Collection<?> col && col.isEmpty())) {
            m.put(k, v);
        }
    }

    private static String juntar(String a, String b) {
        if (a == null || a.isBlank()) {
            return b;
        }
        return b == null || b.isBlank() ? a : a + " " + b;
    }

    static String quando(LocalDateTime t) {
        return t == null ? null : t.format(DATA_HORA);
    }

    /** HTML do chamado/artigo em texto simples, cortado. */
    static String texto(String html, int maximo) {
        if (html == null) {
            return "";
        }
        String t = org.springframework.web.util.HtmlUtils.htmlUnescape(html.replaceAll("(?i)<br\\s*/?>|</p>|</li>|</div>", "\n")
                .replaceAll("<[^>]+>", "")).replaceAll("[ \\t]+", " ").replaceAll("\\n\\s*\\n+", "\n").strip();
        return t.length() > maximo ? t.substring(0, maximo) + "…" : t;
    }

    static String semAcento(String s) {
        return java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

}
