-- Estoque: a pessoa do movimento e quem está com o item passam a apontar para o usuário (quando foi escolhido na lista).
-- O nome continua guardado: vale para quem não tem cadastro e para os movimentos antigos.
ALTER TABLE itsm.estoque_movimento ADD COLUMN IF NOT EXISTS pessoa_id bigint;
ALTER TABLE itsm.estoque_item ADD COLUMN IF NOT EXISTS responsavel_id bigint;

CREATE INDEX IF NOT EXISTS estoque_movimento_pessoa_idx ON itsm.estoque_movimento (pessoa_id) WHERE pessoa_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS estoque_item_responsavel_idx ON itsm.estoque_item (responsavel_id) WHERE responsavel_id IS NOT NULL;

-- Registros antigos: liga só quando o nome digitado é o de um único usuário (nome ou login, sem acento e sem caixa)
WITH nomes AS (
    SELECT itsm.sem_acento(lower(trim(nickname))) AS chave, id FROM system_users WHERE deleted = 0
    UNION
    SELECT lower(trim(username)), id FROM system_users WHERE deleted = 0
), unicos AS (
    SELECT chave, min(id) AS id FROM nomes GROUP BY chave HAVING count(DISTINCT id) = 1
)
UPDATE itsm.estoque_movimento m SET pessoa_id = u.id
FROM unicos u
WHERE m.pessoa_id IS NULL AND m.pessoa IS NOT NULL AND u.chave = itsm.sem_acento(lower(trim(m.pessoa)));

WITH nomes AS (
    SELECT itsm.sem_acento(lower(trim(nickname))) AS chave, id FROM system_users WHERE deleted = 0
    UNION
    SELECT lower(trim(username)), id FROM system_users WHERE deleted = 0
), unicos AS (
    SELECT chave, min(id) AS id FROM nomes GROUP BY chave HAVING count(DISTINCT id) = 1
)
UPDATE itsm.estoque_item i SET responsavel_id = u.id
FROM unicos u
WHERE i.responsavel_id IS NULL AND i.responsavel IS NOT NULL AND i.situacao = 'em_uso'
  AND u.chave = itsm.sem_acento(lower(trim(i.responsavel)));
