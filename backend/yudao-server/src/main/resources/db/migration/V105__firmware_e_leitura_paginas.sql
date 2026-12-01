-- SNMP: firmware e a descrição do aparelho (sysDescr) passam a ficar na ficha do ativo.
ALTER TABLE cmdb.ativo ADD COLUMN IF NOT EXISTS firmware varchar(100);
ALTER TABLE cmdb.ativo ADD COLUMN IF NOT EXISTS descricao_snmp varchar(500);

-- Contador de páginas das impressoras, uma leitura por dia (a última do dia vale), para o relatório de páginas por mês.
CREATE TABLE IF NOT EXISTS cmdb.leitura_paginas (
    ativo_id bigint    NOT NULL,
    dia      date      NOT NULL,
    paginas  bigint    NOT NULL,
    lido_em  timestamp NOT NULL DEFAULT now(),
    PRIMARY KEY (ativo_id, dia)
);
COMMENT ON TABLE cmdb.leitura_paginas IS 'Contador de páginas por impressora e dia (SNMP)';

-- O contador que já está guardado vira a primeira leitura
INSERT INTO cmdb.leitura_paginas (ativo_id, dia, paginas, lido_em)
SELECT id, COALESCE(ultimo_contato::date, current_date), paginas, COALESCE(ultimo_contato, now())
FROM cmdb.ativo
WHERE paginas IS NOT NULL AND paginas >= 0 AND deleted = 0
ON CONFLICT DO NOTHING;
