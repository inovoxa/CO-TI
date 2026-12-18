-- E-mails com a moldura nova (EmailLayout) e o nome CTI (Centro de Tecnologia da Informação).
--
-- 1. Modelos padrão reescritos para a moldura: botão (a.botao), tabela de dados (table.dados) e citação (blockquote).
--    Só troca o modelo que ainda é o padrão antigo (md5 igual): quem já editou fica com o seu.
-- 2. Modelos novos para avisos que só iam ao sino: prazo de SLA perto de vencer e automação no AD que falhou.
-- 3. "CO-TI" vira "CTI" nos textos (assuntos, base de conhecimento, armazenamento, cliente do portal). Identificadores
--    técnicos (schema, códigos coti_*, cabeçalhos X-CO-TI-*) não mudam. Responder a e-mail antigo "[CO-TI #123]" continua
--    caindo no chamado: o coletor lê o número depois do "#", seja qual for o texto antes.
-- 4. O menu "E-mail" herdado do yudao (contas, modelos e registro que nenhuma parte do CTI usa) sai do ar; as duas contas
--    de demonstração dele (qq.com, 163.com) vão para a lixeira. O e-mail do CTI fica num lugar só: Service Desk > E-mail.

-- ------------------------------------------------------------------ 1. modelos padrão
UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} aberto</h2>
<p>Recebemos o chamado e ele já está na fila da equipe de TI.</p>
<table class="dados"><tr><td>Assunto</td><td>{{chamado.titulo}}</td></tr><tr><td>Categoria</td><td>{{chamado.categoria}}</td></tr><tr><td>Prioridade</td><td>{{chamado.prioridade}}</td></tr></table>
<blockquote>{{{chamado.descricao}}}</blockquote>
<p><a class="botao" href="{{chamado.link}}">Acompanhar o chamado</a></p>$m$
WHERE evento = 'criado' AND md5(corpo) = '3e6fd1e03dc07d14814ff7cdfeb69317';

UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} para você</h2>
<p>O chamado foi atribuído a você ou à sua equipe.</p>
<table class="dados"><tr><td>Assunto</td><td>{{chamado.titulo}}</td></tr><tr><td>Solicitante</td><td>{{chamado.solicitante}}</td></tr><tr><td>Prioridade</td><td>{{chamado.prioridade}}</td></tr><tr><td>Solucionar até</td><td>{{chamado.prazo}}</td></tr></table>
<blockquote>{{{chamado.descricao}}}</blockquote>
<p><a class="botao" href="{{chamado.link}}">Abrir o chamado</a></p>$m$
WHERE evento = 'atribuido' AND md5(corpo) = 'cbfb96eab0473be5c5d6149f65459c93';

UPDATE itsm.email_evento SET corpo = $m$<h2>Novo andamento no chamado #{{chamado.id}}</h2>
<p><b>{{autor}}</b> escreveu em <b>{{chamado.titulo}}</b>:</p>
<blockquote>{{{conteudo}}}</blockquote>
<p><a class="botao" href="{{chamado.link}}">Ver o chamado</a></p>
<p>Para responder, é só responder este e-mail.</p>$m$
WHERE evento = 'acompanhamento' AND md5(corpo) = 'f0009a6d2b0236f036337b6e6180f209';

UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} solucionado</h2>
<p>A equipe registrou a solução de <b>{{chamado.titulo}}</b>:</p>
<blockquote>{{{conteudo}}}</blockquote>
<p>Se resolveu, aprove a solução. Se não, responda este e-mail contando o que falta: o chamado volta para a equipe.</p>
<p><a class="botao" href="{{chamado.link}}">Aprovar a solução</a></p>$m$
WHERE evento = 'solucao' AND md5(corpo) = 'b424ca2d3ff69cf171b4ae5f336f7ad2';

UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} fechado</h2>
<p>O chamado <b>{{chamado.titulo}}</b> foi encerrado. Obrigado por usar o atendimento da TI.</p>
<p>Leva menos de um minuto contar como foi: a sua avaliação ajuda a equipe a melhorar.</p>
<p><a class="botao" href="{{chamado.link}}">Avaliar o atendimento</a></p>$m$
WHERE evento = 'fechado' AND md5(corpo) = '32bb1890cde6e47c4bdd4dd3e640ffdb';

UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} reaberto</h2>
<p>O chamado <b>{{chamado.titulo}}</b> voltou para a equipe: a solução não resolveu ou faltou algo.</p>
<table class="dados"><tr><td>Prioridade</td><td>{{chamado.prioridade}}</td></tr><tr><td>Solucionar até</td><td>{{chamado.prazo}}</td></tr></table>
<p><a class="botao" href="{{chamado.link}}">Abrir o chamado</a></p>$m$
WHERE evento = 'reaberto' AND md5(corpo) = 'd7840bc10eabc63a3bebec9f0014c969';

UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} pendente</h2>
<p>O chamado <b>{{chamado.titulo}}</b> está aguardando uma informação ou um terceiro (fornecedor, peça, outra área).</p>
<p>Se a equipe pediu alguma informação, responda este e-mail: a resposta entra direto no chamado.</p>
<p><a class="botao" href="{{chamado.link}}">Ver o chamado</a></p>$m$
WHERE evento = 'pendente' AND md5(corpo) = '25ef845d3e8be8df004826e5a50b88c8';

UPDATE itsm.email_evento SET corpo = $m$<h2>Sua aprovação é necessária</h2>
<p><b>{{chamado.solicitante}}</b> fez um pedido que precisa da sua aprovação.</p>
<table class="dados"><tr><td>Pedido</td><td>#{{chamado.id}} {{chamado.titulo}}</td></tr><tr><td>Categoria</td><td>{{chamado.categoria}}</td></tr></table>
<blockquote>{{{chamado.descricao}}}</blockquote>
<p><a class="botao" href="{{portal}}/aprovacoes">Aprovar ou recusar</a></p>$m$
WHERE evento = 'aprovacao' AND md5(corpo) = '9d6cd752b81549349d662856530076b7';

UPDATE itsm.email_evento SET corpo = $m$<h2>Pedido #{{chamado.id}} aprovado</h2>
<p>O pedido <b>{{chamado.titulo}}</b> foi aprovado e segue para atendimento.</p>
<p><a class="botao" href="{{chamado.link}}">Ver o chamado</a></p>$m$
WHERE evento = 'aprovado' AND md5(corpo) = '69cb1494d340c1c57b2633546adb0cfe';

UPDATE itsm.email_evento SET corpo = $m$<h2>Pedido #{{chamado.id}} recusado</h2>
<p>O pedido <b>{{chamado.titulo}}</b> foi recusado na aprovação. O motivo está no chamado.</p>
<p><a class="botao" href="{{chamado.link}}">Ver o motivo</a></p>$m$
WHERE evento = 'recusado' AND md5(corpo) = 'c6da6711d2448c7287285195071d65b9';

UPDATE itsm.email_evento SET corpo = $m$<h2>Chamado #{{chamado.id}} escalonado</h2>
<p class="aviso">O SLA escalonou este chamado: o prazo está ficando curto.</p>
<table class="dados"><tr><td>Assunto</td><td>{{chamado.titulo}}</td></tr><tr><td>Prioridade</td><td>{{chamado.prioridade}}</td></tr><tr><td>Solucionar até</td><td>{{chamado.prazo}}</td></tr></table>
<p><a class="botao" href="{{chamado.link}}">Abrir o chamado</a></p>$m$
WHERE evento = 'escalonado' AND md5(corpo) = '169e077705d6ec725e2ef6a15f470782';

UPDATE itsm.email_evento SET corpo = $m$<h2>Mudança aguardando a sua aprovação</h2>
<p><b>{{autor}}</b> pediu a sua aprovação para a mudança abaixo.</p>
<table class="dados"><tr><td>Mudança</td><td>#{{mudanca.id}} {{mudanca.titulo}}</td></tr><tr><td>Tipo</td><td>{{mudanca.tipo}}</td></tr><tr><td>Janela</td><td>{{mudanca.janela}}</td></tr></table>
<blockquote>{{comentario}}</blockquote>
<p><a class="botao" href="{{link}}">Ver e responder</a></p>$m$
WHERE evento = 'mudanca-aprovacao' AND md5(corpo) = '6591cb747de4bb2a6e615cbf44e2707c';

UPDATE itsm.email_evento SET corpo = $m$<h2>Contrato perto do prazo</h2>
<p class="aviso">O contrato <b>{{contrato.nome}}</b> tem prazo em <b>{{contrato.prazo}}</b>: {{contrato.oque}}.</p>
<table class="dados"><tr><td>Número</td><td>{{contrato.numero}}</td></tr><tr><td>Fornecedor</td><td>{{contrato.fornecedor}}</td></tr><tr><td>Prazo</td><td>{{contrato.prazo}}</td></tr></table>
<p><a class="botao" href="{{link}}">Abrir o contrato</a></p>$m$
WHERE evento = 'contrato-vencendo' AND md5(corpo) = 'ae6e988e7442617ce21ff71bbc21c7d7';

UPDATE itsm.email_evento SET corpo = $m$<h2>Licença perto de expirar</h2>
<p class="aviso">A licença <b>{{licenca.nome}}</b> expira em <b>{{licenca.expira}}</b>.</p>
<table class="dados"><tr><td>Em uso</td><td>{{licenca.uso}}</td></tr><tr><td>Expira em</td><td>{{licenca.expira}}</td></tr></table>
<p><a class="botao" href="{{link}}">Abrir a licença</a></p>$m$
WHERE evento = 'licenca-vencendo' AND md5(corpo) = '595aa04d346cab6533fd7f19c805143f';

UPDATE itsm.email_evento SET corpo = $m$<h2>🔴 Fora do ar: {{monitor.nome}}</h2>
<table class="dados"><tr><td>Endereço</td><td>{{monitor.alvo}}</td></tr><tr><td>Unidade</td><td>{{monitor.unidade}}</td></tr><tr><td>Desde</td><td>{{monitor.desde}}</td></tr></table>
<blockquote>{{monitor.msg}}</blockquote>
<p><a class="botao" href="{{link}}">Ver o monitor</a></p>$m$
WHERE evento = 'monitor-caiu' AND md5(corpo) = 'cf83b320aa9c4772674bf6eeaaafa6b1';

UPDATE itsm.email_evento SET corpo = $m$<h2>🟢 Normalizado: {{monitor.nome}}</h2>
<p>O monitor voltou ao ar.</p>
<table class="dados"><tr><td>Endereço</td><td>{{monitor.alvo}}</td></tr><tr><td>Unidade</td><td>{{monitor.unidade}}</td></tr><tr><td>Voltou em</td><td>{{monitor.desde}}</td></tr><tr><td>Tempo fora</td><td>{{monitor.duracao}}</td></tr></table>
<p><a class="botao" href="{{link}}">Ver o monitor</a></p>$m$
WHERE evento = 'monitor-voltou' AND md5(corpo) = '0164aa537b563caffa608f97c88a3a15';

UPDATE itsm.email_evento SET corpo = $m$<h2>Certificado perto de vencer</h2>
<p class="aviso">O certificado TLS de <b>{{monitor.nome}}</b> vence em <b>{{monitor.dias}} dias</b>.</p>
<table class="dados"><tr><td>Endereço</td><td>{{monitor.alvo}}</td></tr><tr><td>Válido até</td><td>{{monitor.validade}}</td></tr></table>
<p><a class="botao" href="{{link}}">Ver o monitor</a></p>$m$
WHERE evento = 'monitor-certificado' AND md5(corpo) = '8335d02d26e6e17971a634a09862c13b';

UPDATE itsm.email_evento SET corpo = $m$<h2>{{unidade.nome}}: resumo de {{mes}}</h2>
<p><b>Chamados</b></p>
<table class="dados"><tr><td>Abertos no mês</td><td>{{chamados.abertos}}</td></tr><tr><td>Solucionados no mês</td><td>{{chamados.solucionados}}</td></tr><tr><td>Dentro do prazo (SLA)</td><td>{{chamados.sla}}</td></tr><tr><td>Ainda abertos hoje</td><td>{{chamados.em_aberto}}</td></tr></table>
<p><b>Rede</b></p>
<table class="dados"><tr><td>Disponibilidade do link principal</td><td>{{links.disponibilidade}}</td></tr><tr><td>Horas com o link fora</td><td>{{links.horas_fora}}</td></tr></table>
<p><b>Computadores</b></p>
<table class="dados"><tr><td>Em uso</td><td>{{computadores.em_uso}}</td></tr><tr><td>Com sistema sem suporte</td><td>{{computadores.sem_suporte}}</td></tr><tr><td>Para substituir</td><td>{{renovacao.substituir}}</td></tr><tr><td>Para melhorar</td><td>{{renovacao.melhorar}}</td></tr></table>
<p><a class="botao" href="{{link}}">Abrir o painel da unidade</a></p>$m$
WHERE evento = 'relatorio-unidade' AND md5(corpo) = 'c94842901902f512cbe90bc750f0444a';

UPDATE itsm.email_evento SET corpo = $m$<h2>Termo de responsabilidade para assinar</h2>
<p>Olá, {{pessoa}}.</p>
<p>Você recebeu da equipe de TI o equipamento abaixo. Leia e assine o termo de responsabilidade no portal, com o seu login.</p>
<table class="dados"><tr><td>Equipamento</td><td>{{item}}</td></tr></table>
<p><a class="botao" href="{{link}}">Abrir meus termos</a></p>$m$
WHERE evento = 'termo-pendente' AND md5(corpo) = '8af90010ea006c525ac323c6fbd9bc06';

-- ------------------------------------------------------------------ 2. modelos novos
INSERT INTO itsm.email_evento (evento, nome, ativo, assunto, corpo, ordem, destinatarios_fixos, variaveis) VALUES
('sla-atendimento', 'Prazo para assumir perto de vencer', true,
 '[CTI #{{chamado.id}}] Assumir até {{prazo}}: {{chamado.titulo}}',
 $m$<h2>Chamado #{{chamado.id}} esperando alguém assumir</h2>
<p class="aviso">O prazo para assumir este chamado vence em <b>{{prazo}}</b>.</p>
<table class="dados"><tr><td>Assunto</td><td>{{chamado.titulo}}</td></tr><tr><td>Assumir até</td><td>{{prazo}}</td></tr></table>
<p><a class="botao" href="{{link}}">Assumir o chamado</a></p>$m$,
 12, 'Técnicos e equipes do chamado', '{{chamado.id}} {{chamado.titulo}} {{prazo}} {{link}}'),
('sla-solucao', 'Prazo para solucionar perto de vencer', true,
 '[CTI #{{chamado.id}}] Solucionar até {{prazo}}: {{chamado.titulo}}',
 $m$<h2>Chamado #{{chamado.id}} perto do prazo</h2>
<p class="aviso">O prazo para solucionar este chamado vence em <b>{{prazo}}</b>.</p>
<table class="dados"><tr><td>Assunto</td><td>{{chamado.titulo}}</td></tr><tr><td>Solucionar até</td><td>{{prazo}}</td></tr></table>
<p><a class="botao" href="{{link}}">Abrir o chamado</a></p>$m$,
 13, 'Técnicos e equipes do chamado', '{{chamado.id}} {{chamado.titulo}} {{prazo}} {{link}}'),
('execucao-ad-erro', 'Automação no AD falhou', true,
 '[CTI #{{chamado.id}}] Automação no AD falhou: {{acao}}',
 $m$<h2>A automação no AD não concluiu</h2>
<p class="aviso">A ação <b>{{acao}}</b> do chamado #{{chamado.id}} terminou com erro e precisa de alguém da equipe.</p>
<table class="dados"><tr><td>Chamado</td><td>#{{chamado.id}} {{chamado.titulo}}</td></tr><tr><td>Ação</td><td>{{acao}}</td></tr></table>
<p><a class="botao" href="{{link}}">Ver a execução no AD</a></p>$m$,
 14, 'Técnicos do chamado e coordenação dos chamados', '{{chamado.id}} {{chamado.titulo}} {{acao}} {{link}}')
ON CONFLICT (evento) DO NOTHING;

-- ------------------------------------------------------------------ 3. CO-TI → CTI nos textos
UPDATE itsm.email_evento SET assunto = replace(assunto, 'CO-TI', 'CTI') WHERE assunto LIKE '%CO-TI%';
UPDATE itsm.email_evento SET corpo = replace(corpo, 'CO-TI', 'CTI') WHERE corpo LIKE '%CO-TI%';
UPDATE itsm.kb_categoria SET nome = replace(nome, 'CO-TI', 'CTI'), descricao = replace(descricao, 'CO-TI', 'CTI')
WHERE nome LIKE '%CO-TI%' OR descricao LIKE '%CO-TI%';
UPDATE itsm.kb_artigo SET titulo = replace(titulo, 'CO-TI', 'CTI'), resumo = replace(resumo, 'CO-TI', 'CTI'),
                          conteudo = replace(conteudo, 'CO-TI', 'CTI'), texto = replace(texto, 'CO-TI', 'CTI')
WHERE titulo LIKE '%CO-TI%' OR resumo LIKE '%CO-TI%' OR conteudo LIKE '%CO-TI%' OR texto LIKE '%CO-TI%';
UPDATE infra_file_config SET name = replace(name, 'CO-TI', 'CTI') WHERE name LIKE '%CO-TI%';
UPDATE system_oauth2_client SET name = replace(name, 'CO-TI', 'CTI'), description = replace(description, 'CO-TI', 'CTI')
WHERE name LIKE '%CO-TI%' OR description LIKE '%CO-TI%';
-- nome padrão da instância (Identidade visual): só se ainda for o padrão antigo
UPDATE infra_config SET value = 'Centro de Tecnologia da Informação' WHERE config_key = 'coti.marca.nome' AND value = 'Centro de Operações de TI';

-- ------------------------------------------------------------------ 4. menu de e-mail do yudao fora do ar
UPDATE system_menu SET status = 1, visible = false WHERE id IN (318, 319, 324, 329, 331);
UPDATE system_mail_account SET deleted = 1 WHERE mail IN ('7684413@qq.com', 'ydym_test@163.com');
