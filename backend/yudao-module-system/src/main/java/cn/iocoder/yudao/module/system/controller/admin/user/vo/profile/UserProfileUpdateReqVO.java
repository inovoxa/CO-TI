package cn.iocoder.yudao.module.system.controller.admin.user.vo.profile;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;


@Schema(description = "管理后台 - 用户个人信息更新 Request VO")
@Data
public class UserProfileUpdateReqVO {

    @Schema(description = "用户昵称", example = "芋艿")
    @Size(max = 100, message = "O nome pode ter no máximo 100 caracteres")
    private String nickname;

    @Schema(description = "用户邮箱", example = "yudao@iocoder.cn")
    @Email(message = "E-mail inválido")
    @Size(max = 128, message = "O e-mail pode ter no máximo 128 caracteres")
    private String email;

    @Schema(description = "手机号码", example = "15601691300")
    @Pattern(regexp = "^$|^\\+?[0-9][0-9 ()-]{6,22}[0-9]$", message = "Telefone inválido")
    private String mobile;

    @Schema(description = "用户性别，参见 SexEnum 枚举类", example = "1")
    private Integer sex;

    @Schema(description = "角色头像", example = "https://www.iocoder.cn/1.png")
    // a foto enviada fica no armazenamento local, com endereço relativo (/admin-api/infra/file/...): o @URL recusava
    @Size(max = 512, message = "Endereço da foto muito longo")
    @Pattern(regexp = "^$|^(https?://|/admin-api/infra/file/)\\S+$", message = "Endereço da foto inválido")
    private String avatar;

}
