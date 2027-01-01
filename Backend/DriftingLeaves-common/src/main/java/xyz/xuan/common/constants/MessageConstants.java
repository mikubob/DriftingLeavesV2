package xyz.xuan.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 账号、授权与后台管理共用的错误提示
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MessageConstants {

    // 账号与会话
    public static final String INVALID_CREDENTIALS = "账号或密码错误";
    public static final String ACCOUNT_DISABLED = "账号已停用";
    public static final String LOGIN_EXPIRED = "登录已失效";

    // 第三方授权
    public static final String OAUTH_SESSION_MISMATCH = "请使用原会话完成授权";
    public static final String OAUTH_CODE_INVALID = "授权码无效或已过期";
    public static final String OAUTH_SERVICE_UNAVAILABLE = "第三方授权服务不可用";

    // 后台管理与数据约束
    public static final String USER_NOT_FOUND = "用户不存在";
    public static final String ROLE_NOT_FOUND = "角色不存在";
    public static final String MENU_NOT_FOUND = "菜单不存在";
    public static final String PERMISSION_NOT_FOUND = "权限不存在";
    public static final String CATEGORY_NOT_FOUND = "分类不存在";
    public static final String TAG_NOT_FOUND = "标签不存在";
    public static final String ARTICLE_NOT_FOUND = "文章不存在";
    public static final String ARTICLE_SLUG_CONFLICT = "文章别名已占用";
    public static final String FRIEND_LINK_NOT_FOUND = "友链不存在";
    public static final String FRIEND_LINK_GROUP_NOT_FOUND = "友链分组不存在";
    public static final String FRIEND_LINK_GROUP_NAME_CONFLICT = "友链分组名称已存在";
    public static final String EXPERIENCE_NOT_FOUND = "经历不存在";
    public static final String EXPERIENCE_TYPE_NOT_FOUND = "经历类型不存在";
    public static final String EXPERIENCE_TYPE_NAME_CONFLICT = "经历类型名称已存在";
    public static final String SKILL_NOT_FOUND = "技能不存在";
    public static final String SKILL_GROUP_NOT_FOUND = "技能分组不存在";
    public static final String SKILL_GROUP_NAME_CONFLICT = "技能分组名称已存在";
    public static final String SOCIAL_LINK_NOT_FOUND = "社交链接不存在";
    public static final String SUBSCRIPTION_NOT_FOUND = "暂无订阅记录";
    public static final String DATA_CONFLICT = "数据约束冲突";
}
