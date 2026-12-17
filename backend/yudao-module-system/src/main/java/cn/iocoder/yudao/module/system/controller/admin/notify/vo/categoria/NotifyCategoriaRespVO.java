package cn.iocoder.yudao.module.system.controller.admin.notify.vo.categoria;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Categoria de notificação do sino, com o que a pessoa ainda não leu")
public record NotifyCategoriaRespVO(String id, String nome, String icone, boolean ativa, long naoLidas) {
}
