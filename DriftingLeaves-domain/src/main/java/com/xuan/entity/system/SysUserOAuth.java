package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

/**
 * 通过平台标识和第三方用户标识关联本站账号。
 * 每用户每平台一个账号，不存第三方Token。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_user_oauth")
public class SysUserOAuth implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，第三方账号绑定 ID
     */
    @TableId(value = "oauth_id", type = IdType.AUTO)
    private Long oauthId;

    /**
     * 本站用户 ID；Sa-Token使用此 ID 登录
     */
    @TableField("user_id")
    private Long userId;

    /**
     * JustAuth平台标识，服务端固定为QQ、GITHUB等大写值
     */
    @TableField("source")
    private String source;

    /**
     * JustAuth返回的稳定用户标识，区分大小写，不使用昵称或邮箱
     */
    @ToString.Exclude
    @TableField("uuid")
    private String uuid;

    /**
     * 绑定时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
