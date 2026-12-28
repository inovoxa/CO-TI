-- Menu lateral sem repetição.
--
-- Centro de Operações: fica só o Mapa. "Links por unidade" e "Equipamentos por unidade" repetiam o Monitoramento e o
-- Inventário; saem do menu, mas continuam abrindo pelos cartões do Mapa (visible = false mantém a rota e a permissão).
-- Com um item só e always_show desligado, o menu mostra "Mapa" direto, sem a pasta em volta.
UPDATE system_menu SET visible = false WHERE id IN (50040, 50050) AND deleted = 0;
UPDATE system_menu SET name = 'Mapa', icon = 'ep:map-location' WHERE id = 50010 AND deleted = 0;
UPDATE system_menu SET always_show = false WHERE id = 50000 AND deleted = 0;

-- Assistente IA: já tem o ícone no topo de toda tela e o botão "Perguntar ao assistente" no início. Sai do menu lateral,
-- mas a tela continua existindo para o ícone e para quem tem o link.
UPDATE system_menu SET visible = false WHERE id = 54000 AND deleted = 0;
