-- Logs: o lugar da Busca no menu passa a ser do Histórico do navegador (relatório a partir do arquivo local); o relatório
-- a partir do firewall fica na Navegação.
-- A Busca só sai do menu: a rota continua, porque os Painéis e a Análise abrem a Busca já filtrada ao clicar num quadro.
UPDATE system_menu SET visible = false, update_time = CURRENT_TIMESTAMP WHERE id = 56020;

UPDATE system_menu SET sort = 2, update_time = CURRENT_TIMESTAMP WHERE id = 56050;  -- Histórico do navegador
UPDATE system_menu SET sort = 3, update_time = CURRENT_TIMESTAMP WHERE id = 56040;  -- Navegação
UPDATE system_menu SET sort = 5, update_time = CURRENT_TIMESTAMP WHERE id = 56030;  -- Fontes
