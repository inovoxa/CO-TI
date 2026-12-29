-- O agente OCS informa o login como "PMA/joao" (barra normal) e só "PMA\joao" perdia o domínio: o login ficava com
-- o prefixo, não batia com o AD nem com o usuário do portal, e a máquina não aparecia no "Meu computador" da pessoa.
-- Tira o domínio dos logins já gravados e liga cada máquina à pessoa do mesmo jeito que o UsuarioDoLogin faz:
-- primeiro o vínculo com o AD, senão o usuário de mesmo login (um só; com dois, só se um deles estiver ativo).
UPDATE cmdb.ativo
   SET usuario_login = nullif(btrim(regexp_replace(usuario_login, '^.*[\\/]', '')), '')
 WHERE usuario_login ~ '[\\/]';

UPDATE cmdb.ativo a
   SET usuario_id = coalesce(
           (SELECT v.user_id FROM identidade.vinculo_ad v
             WHERE v.deleted = 0 AND lower(v.login) = lower(split_part(a.usuario_login, '@', 1))
             ORDER BY v.id LIMIT 1),
           (SELECT CASE WHEN count(*) = 1 THEN min(u.id)
                        WHEN count(*) FILTER (WHERE u.status = 0) = 1 THEN min(u.id) FILTER (WHERE u.status = 0) END
              FROM system_users u
             WHERE u.deleted = 0 AND lower(u.username) = lower(split_part(a.usuario_login, '@', 1))))
 WHERE a.usuario_id IS NULL AND a.usuario_login IS NOT NULL AND a.deleted = 0;
