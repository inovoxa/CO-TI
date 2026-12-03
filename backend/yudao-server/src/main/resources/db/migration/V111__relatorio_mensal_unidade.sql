-- Relatório mensal por unidade, por e-mail, para o responsável do departamento da unidade (Sistema → Departamentos →
-- Responsável). Vai no dia 1 de cada mês com o mês anterior: chamados, SLA, disponibilidade dos links, computadores e
-- plano de renovação. Começa DESLIGADO: ligue em Service Desk → Configurações de e-mail quando os responsáveis estiverem
-- cadastrados (sem responsável, a unidade não recebe).
INSERT INTO itsm.email_evento (evento, nome, ativo, ordem, assunto, corpo, destinatarios_fixos, variaveis) VALUES
('relatorio-unidade', 'Relatório mensal da unidade', false, 40,
 '[CO-TI] {{unidade.nome}}: resumo de {{mes}}',
 '<p>Resumo de <b>{{mes}}</b> da unidade <b>{{unidade.nome}}</b>.</p>'
 || '<p><b>Chamados</b><br>Abertos no mês: {{chamados.abertos}}<br>Solucionados no mês: {{chamados.solucionados}}<br>'
 || 'Dentro do prazo (SLA): {{chamados.sla}}<br>Ainda abertos hoje: {{chamados.em_aberto}}</p>'
 || '<p><b>Rede</b><br>Disponibilidade do link principal: {{links.disponibilidade}}<br>Horas com o link fora: {{links.horas_fora}}</p>'
 || '<p><b>Computadores</b><br>Em uso: {{computadores.em_uso}}<br>Com sistema sem suporte: {{computadores.sem_suporte}}<br>'
 || 'Para substituir: {{renovacao.substituir}} · para melhorar: {{renovacao.melhorar}}</p>'
 || '<p><a href="{{link}}">Abrir o painel da unidade</a></p>',
 'Responsável do departamento da unidade',
 '{{unidade.nome}} {{mes}} {{chamados.abertos}} {{chamados.solucionados}} {{chamados.sla}} {{chamados.em_aberto}} {{links.disponibilidade}} {{links.horas_fora}} {{computadores.em_uso}} {{computadores.sem_suporte}} {{renovacao.substituir}} {{renovacao.melhorar}} {{link}}')
ON CONFLICT (evento) DO NOTHING;
