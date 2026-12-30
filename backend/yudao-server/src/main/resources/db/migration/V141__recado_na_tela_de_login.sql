-- Recado geral marcado por quem publica aparece também na tela de login, antes de a pessoa entrar
-- (ex.: "Sistema em manutenção hoje às 18h", "AD fora do ar"). A página é pública: só título, texto e período.
ALTER TABLE calendario.recado ADD COLUMN na_tela_de_login bool NOT NULL DEFAULT false;
