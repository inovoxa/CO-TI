-- Estoque ligado ao inventário: a peça retirada (ou devolvida) pode dizer em qual máquina foi instalada (ou de qual saiu).
-- O movimento aparece na ficha do ativo, e uma troca de memória ou disco registrada assim não abre o alerta de peça retirada.
ALTER TABLE itsm.estoque_movimento ADD COLUMN IF NOT EXISTS ativo_id int8 NULL;
CREATE INDEX IF NOT EXISTS idx_itsm_estoque_mov_ativo ON itsm.estoque_movimento (ativo_id) WHERE ativo_id IS NOT NULL;
