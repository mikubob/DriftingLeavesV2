package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.LoginMethodEnum;

/**
 * 登录日志分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LoginLogQueryDTO extends LogPageQuery {

    // 登录入口，BLOG 或 ADMIN
    private String loginEntry;

    // 登录方式，USERNAME、EMAIL、GITHUB 或 GITEE
    private String loginMethod;

    /**
     * 校验登录入口
     *
     * @return 未指定或与入口枚举名一致时通过
     */
    @AssertTrue
    public boolean isLoginEntryValid() {
        return StrUtil.isBlank(loginEntry) || EnumUtil.contains(LoginEntryEnum.class, loginEntry);
    }

    /**
     * 校验登录方式
     *
     * @return 未指定或与登录方式枚举名一致时通过
     */
    @AssertTrue
    public boolean isLoginMethodValid() {
        return StrUtil.isBlank(loginMethod) || EnumUtil.contains(LoginMethodEnum.class, loginMethod);
    }
}
