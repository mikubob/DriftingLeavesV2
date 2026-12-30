package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * 密码登录成功后返回的会话信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginTokenVO {

    // 当前端的登录令牌
    @ToString.Exclude
    private String token;

    // 令牌剩余有效时间，单位为秒
    private long expiresIn;
}
