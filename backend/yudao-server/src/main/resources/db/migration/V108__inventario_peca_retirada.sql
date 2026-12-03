-- Alerta de peça retirada: memória ou disco do computador diminuíram (o agente grava a mudança no histórico).
-- O limite é a janela em dias: o alerta fica aberto enquanto a redução tiver acontecido nesse prazo e a peça não voltar.
INSERT INTO cmdb.alerta_regra (id, codigo, nome, ativo, abrir_chamado, limite, urgencia) VALUES
(8, 'peca_retirada', 'Memória ou disco diminuíram (peça retirada)', true, false, 30, 3);

-- O histórico é lido por campo e data na avaliação dos alertas e no relatório de movimentações
CREATE INDEX IF NOT EXISTS ix_cmdb_historico_campo_quando ON cmdb.historico (campo, quando) WHERE deleted = 0;
