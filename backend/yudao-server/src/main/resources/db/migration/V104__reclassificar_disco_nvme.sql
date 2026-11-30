-- A classificação do tipo de disco passou a reconhecer NVMe sem "SSD" no nome (pelo modelo OEM, pelo fabricante e pela
-- série no formato EUI-64). Os ativos que estavam como HD ou desconhecido voltam a ser classificados na subida do backend
-- (DiscoTipoInicializacao), a partir dos discos já registrados. SSD e misto não mudam com a regra nova.
-- Só os que têm os dados do agente nos discos: sem eles (cadastro manual, importação) não haveria como reclassificar.
UPDATE cmdb.ativo a SET disco_tipo = NULL
WHERE a.disco_tipo IN ('hdd', 'desconhecido') AND a.deleted = 0
  AND EXISTS (SELECT 1 FROM cmdb.ativo_componente c
              WHERE c.ativo_id = a.id AND c.tipo = 'disco' AND c.deleted = 0 AND c.dados NOT IN ('', '{}'));
