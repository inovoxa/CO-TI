-- Telefones cadastrados sozinhos pela descoberta de rede ficavam com a unidade do computador que varreu a rede, marcada
-- como "escolhida à mão": por isso não acompanhavam as faixas de IP. Desmarca os que ninguém trocou de unidade depois
-- (troca feita por pessoa no histórico, que não seja a das faixas). Depois, "Aplicar nos ativos agora" (ou salvar uma
-- faixa) põe cada um na unidade da faixa do IP.
UPDATE cmdb.ativo a SET dept_manual = false, update_time = now()
WHERE a.deleted = 0 AND a.tipo = 'telefone' AND a.dept_manual = true
  AND EXISTS (SELECT 1 FROM cmdb.historico h WHERE h.ativo_id = a.id AND h.deleted = 0 AND h.campo = 'cadastro'
              AND h.depois LIKE 'Cadastrado sozinho: telefone%')
  AND NOT EXISTS (SELECT 1 FROM cmdb.historico h WHERE h.ativo_id = a.id AND h.deleted = 0 AND h.campo = 'dept_id'
                  AND h.user_id IS NOT NULL AND coalesce(h.depois, '') NOT LIKE '%(pela faixa de IP)%');
