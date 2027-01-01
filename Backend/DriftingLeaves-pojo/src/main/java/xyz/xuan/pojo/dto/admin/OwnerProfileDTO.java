package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 站长公开资料表单
 */
@Data
public class OwnerProfileDTO {

    // 站长公开昵称
    @Size(max = 64)
    private String nickname;

    // 站长头像对象键
    @Size(max = 512)
    private String avatar;

    // 站长简介
    @Size(max = 500)
    private String intro;

    // 资料卡背景图对象键
    @Size(max = 512)
    private String cardBackground;
}
