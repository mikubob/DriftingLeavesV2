package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import xyz.xuan.pojo.enums.OauthSource;

import java.time.LocalDateTime;

/**
 * 第三方账号绑定
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserOauth {

    // 绑定 ID
    private Long id;

    // 本站用户 ID
    private Long userId;

    // 第三方登录平台
    private OauthSource source;

    // 第三方平台用户唯一标识
    private String uuid;

    // 绑定时间
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
