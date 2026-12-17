package cn.iocoder.yudao.module.system.service.notify;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NotifyCategoriasTest {

    @Test
    void categoriaPeloPrefixoDoModelo() {
        assertEquals("servicedesk", NotifyCategorias.de("coti_chamado_criado"));
        assertEquals("servicedesk", NotifyCategorias.de("coti_execucao_ad_erro"));
        assertEquals("monitoramento", NotifyCategorias.de("coti_monitor_caiu"));
        assertEquals("monitoramento", NotifyCategorias.de("coti_infra_aviso"));
        assertEquals("inventario", NotifyCategorias.de("coti_termo_pendente"));
        assertEquals("agenda", NotifyCategorias.de("coti_agenda_convite"));
        assertEquals("outros", NotifyCategorias.de("modelo_qualquer"));
        assertEquals("outros", NotifyCategorias.de(null));
    }

}
