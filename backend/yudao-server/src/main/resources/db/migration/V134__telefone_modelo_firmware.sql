-- Telefones: o modelo exato e o firmware também são aprendidos por OID, como o número e a série.
--
-- O Avaya responde só "Avaya Phone" na descrição SNMP; o modelo exato (9608G, J139...) está na MIB dele. O modelo
-- como o aparelho informa passa a ficar guardado à parte: é a chave dos OIDs por modelo e não muda quando o campo
-- Modelo recebe o modelo exato (digitado num aparelho ou lido pelo OID aprendido). Só acrescenta: nada é apagado.

ALTER TABLE cmdb.ativo ADD COLUMN modelo_aparelho varchar(255);
COMMENT ON COLUMN cmdb.ativo.modelo_aparelho IS 'Modelo como o aparelho informa por SNMP (chave dos OIDs por modelo de telefone)';

-- até aqui o campo Modelo era sempre o que o aparelho informava
UPDATE cmdb.ativo SET modelo_aparelho = modelo
 WHERE tipo = 'telefone' AND origem = 'snmp' AND coalesce(trim(modelo), '') <> '';

ALTER TABLE cmdb.telefone_oid DROP CONSTRAINT ck_cmdb_telefone_oid_campo;
ALTER TABLE cmdb.telefone_oid ADD CONSTRAINT ck_cmdb_telefone_oid_campo CHECK (campo IN ('numero', 'serie', 'modelo', 'firmware'));
