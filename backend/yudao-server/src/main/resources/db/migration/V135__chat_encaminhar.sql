-- Chat: mensagem encaminhada de outra conversa (texto e anexos copiados), marcada para quem lê saber que não foi
-- escrita ali. Só acrescenta uma coluna: nada é apagado.

ALTER TABLE chat.mensagem ADD COLUMN encaminhada boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN chat.mensagem.encaminhada IS 'Encaminhada de outra conversa (o texto e os anexos foram copiados)';
