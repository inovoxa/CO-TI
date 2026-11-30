-- Aviso no sino quando uma operação no AD termina em erro: para os técnicos do chamado e os coordenadores de chamados
-- (sem coordenador, o Administrador). O link abre a tela Execuções no AD filtrada pelo chamado.
INSERT INTO system_notify_template (id, name, code, nickname, content, type, params, status, remark, creator, updater, deleted) VALUES
(9022, 'Automação no AD falhou', 'coti_execucao_ad_erro', 'Automação no AD',
 'Automação no AD falhou ({acao}) no chamado #{chamado}: {titulo}', 2, '["chamado","titulo","papel","acao","link"]', 0,
 'Para os técnicos do chamado e os coordenadores de chamados', '1', '1', 0);
