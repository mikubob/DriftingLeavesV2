package xyz.xuan.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 两端登录类型与多处鉴权共用的权限码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthConstants {

    // 后台权限注解要求编译期常量
    public static final String ADMIN_LOGIN_TYPE = "admin";

    // 后台登录和访问入口
    public static final String ADMIN_ACCESS = "admin:access";

    // 文章管理范围和图片上传
    public static final String ARTICLE_LIST = "blog:article:list";
    public static final String ARTICLE_DETAILS = "blog:article:details";
    public static final String ARTICLE_ADD = "blog:article:add";
    public static final String ARTICLE_UPDATE = "blog:article:update";
    public static final String ARTICLE_UPDATE_OWN = "blog:article:update:own";
    public static final String ARTICLE_SUBMIT = "blog:article:submit";

    // 后台审核和首页待审数
    public static final String ARTICLE_REVIEW = "blog:article:review";
    public static final String COMMENT_REVIEW = "blog:comment:review";
    public static final String GUESTBOOK_REVIEW = "blog:leave-word:review";
    public static final String FRIEND_LINK_REVIEW = "blog:link:review";

    // 新增、编辑友链和上传 Logo
    public static final String FRIEND_LINK_ADD = "blog:link:add";
    public static final String FRIEND_LINK_UPDATE = "blog:link:update";

    // 新增、编辑经历和上传 Logo
    public static final String EXPERIENCE_ADD = "cv:experience:add";
    public static final String EXPERIENCE_UPDATE = "cv:experience:update";

    // 新增、编辑技能和上传图标
    public static final String SKILL_ADD = "cv:skill:add";
    public static final String SKILL_UPDATE = "cv:skill:update";

    // 全站评论管理范围
    public static final String COMMENT_LIST = "blog:comment:list";
    public static final String COMMENT_REPLY = "blog:comment:reply";

    // 查看他人的私密留言
    public static final String GUESTBOOK_DETAILS = "blog:leave-word:details";

    // 新增、编辑用户和后台上传头像
    public static final String USER_ADD = "system:user:add";
    public static final String USER_UPDATE = "system:user:update";

    // 分配和移除用户角色
    public static final String USER_ROLE_ADD = "system:user:role:add";
    public static final String USER_ROLE_DELETE = "system:user:role:delete";

    // 授予和收回角色权限
    public static final String ROLE_PERMISSION_ADD = "system:permission:role:add";
    public static final String ROLE_PERMISSION_DELETE = "system:permission:role:delete";

    // 资料编辑和对应图片上传
    public static final String SITE_PROFILE_UPDATE = "system:website:update";
    public static final String OWNER_PROFILE_UPDATE = "system:website:owner:update";

    // 新增、编辑社交链接和上传社交图片
    public static final String SOCIAL_LINK_ADD = "system:social-link:add";
    public static final String SOCIAL_LINK_UPDATE = "system:social-link:update";
}
