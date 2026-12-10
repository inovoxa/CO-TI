-- ========== Chamado: unidade escolhida na abertura (Monitoramento → Unidades e endereços) ==========

-- Unidade não é setor: o chamado guarda o vínculo com a unidade cadastrada (monitor_unit.id), escolhida por quem abre
-- (ou a do monitor, nos chamados do monitoramento). O nome vem sempre de monitor_unit. O setor de quem pediu continua
-- em dept_id, só para o escopo de dados. Chamados antigos ficam sem unidade até alguém informar: nada é deduzido do
-- setor.
ALTER TABLE itsm.chamado ADD COLUMN unidade_id bigint NULL;
CREATE INDEX idx_itsm_chamado_unidade ON itsm.chamado (unidade_id) WHERE deleted = 0;
