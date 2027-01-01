-- DriftingLeaves 初始化脚本（MySQL 8.0.13+），执行前请选择目标空库。
-- MySQL 8.0.16 起执行 CHECK 约束，涵盖阅读量、文件字节数、留言与回复、经历日期和技能熟练度。
-- 表名使用小写单数和下划线。菜单控制导航，动作权限控制接口访问。
-- 只有文章可以移入回收站。其他删除直接执行 DELETE，显隐、启停和审核状态只控制业务行为。
-- 表间通过 ID 关联，不建外键。后端在同一事务中检查引用、处理关联数据并删除目标记录。

CREATE TABLE `user` (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户 ID',
    username            VARCHAR(64)  NOT NULL COMMENT '登录用户名，1 至 64 个汉字、英文字母、数字、下划线或短横线，不含 @',
    password_hash       VARCHAR(255) DEFAULT NULL COMMENT '密码哈希，未设置本站密码时为空',
    email               VARCHAR(254) DEFAULT NULL COMMENT '邮箱，未绑定时为空',
    email_verified_time DATETIME     DEFAULT NULL COMMENT '当前绑定邮箱的验证时间，解绑或换成未验证地址时清空',
    nickname            VARCHAR(64)  NOT NULL COMMENT '显示昵称',
    avatar              VARCHAR(512) DEFAULT NULL COMMENT '头像 OSS 对象键',
    intro               VARCHAR(500) DEFAULT NULL COMMENT '个人简介',
    status              TINYINT      NOT NULL DEFAULT 1 COMMENT '账号状态，1 启用，0 禁用',
    last_login_time     DATETIME     DEFAULT NULL COMMENT '最近成功登录时间',
    last_login_ip       VARCHAR(45)  DEFAULT NULL COMMENT '最近成功登录 IP，支持 IPv4 和 IPv6',
    last_login_location VARCHAR(192) DEFAULT NULL COMMENT '最近成功登录 IP 所在地',
    create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username),
    UNIQUE KEY uk_user_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='用户';

CREATE TABLE user_oauth (
    id          BIGINT                  NOT NULL AUTO_INCREMENT COMMENT '绑定 ID',
    user_id     BIGINT                  NOT NULL COMMENT '本站用户 ID',
    source      ENUM('GITHUB', 'GITEE') NOT NULL COMMENT '第三方登录平台',
    uuid        VARCHAR(255) COLLATE utf8mb4_bin NOT NULL COMMENT '平台用户唯一标识，使用平台返回的稳定 ID',
    create_time DATETIME                NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_oauth_user_source (user_id, source),
    UNIQUE KEY uk_oauth_identity (source, uuid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='第三方账号绑定';

CREATE TABLE `role` (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '角色 ID',
    role_name   VARCHAR(64)  NOT NULL COMMENT '角色名称',
    role_key    VARCHAR(64)  NOT NULL COMMENT '角色标识',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '角色状态，1 启用，0 禁用',
    order_num   INT          NOT NULL DEFAULT 0 COMMENT '显示顺序，数值越小越靠前',
    remark      VARCHAR(255) DEFAULT NULL COMMENT '备注',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_key (role_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='角色';

CREATE TABLE user_role (
    id      BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联 ID',
    user_id BIGINT NOT NULL COMMENT '用户 ID',
    role_id BIGINT NOT NULL COMMENT '角色 ID',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id),
    KEY idx_user_role_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='用户与角色关联';

CREATE TABLE menu (
    id                    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '菜单 ID',
    title                 VARCHAR(50)  NOT NULL COMMENT '菜单标题',
    icon                  VARCHAR(50)  DEFAULT NULL COMMENT '图标名称',
    path                  VARCHAR(255) NOT NULL COMMENT '前端路由路径',
    component             VARCHAR(255) DEFAULT NULL COMMENT '页面组件，目录用 RouteView，内嵌页用 Iframe',
    redirect              VARCHAR(255) DEFAULT NULL COMMENT '重定向路由',
    affix                 TINYINT      NOT NULL DEFAULT 0 COMMENT '固定页签，1 是，0 否',
    parent_id             BIGINT       DEFAULT NULL COMMENT '父菜单 ID，顶层为空',
    name                  VARCHAR(255) DEFAULT NULL COMMENT '路由名称，用于页面缓存和按名称跳转',
    hide_in_menu          TINYINT      NOT NULL DEFAULT 0 COMMENT '在导航中隐藏，1 是，0 否',
    url                   VARCHAR(255) DEFAULT NULL COMMENT 'iframe 加载地址或外链地址',
    hide_in_breadcrumb    TINYINT      NOT NULL DEFAULT 1 COMMENT '隐藏面包屑，1 是，0 否',
    hide_children_in_menu TINYINT      NOT NULL DEFAULT 1 COMMENT '隐藏子菜单，1 是，0 否',
    keep_alive            TINYINT      NOT NULL DEFAULT 1 COMMENT '缓存页面，1 是，0 否',
    target                VARCHAR(255) DEFAULT NULL COMMENT '外链打开方式，如 _blank、_self、_parent',
    is_disable            TINYINT      NOT NULL DEFAULT 0 COMMENT '菜单禁用，1 是，0 否',
    order_num             INT          NOT NULL DEFAULT 1 COMMENT '同级显示顺序，数值越小越靠前',
    create_time           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_menu_parent_order (parent_id, order_num)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='后台菜单';

CREATE TABLE role_menu (
    id      BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联 ID',
    role_id BIGINT NOT NULL COMMENT '角色 ID',
    menu_id BIGINT NOT NULL COMMENT '菜单 ID',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_menu (role_id, menu_id),
    KEY idx_role_menu_menu (menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='角色与后台菜单关联';

CREATE TABLE permission (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '权限 ID',
    menu_id         BIGINT       NOT NULL COMMENT '所属菜单 ID',
    permission_desc VARCHAR(100) NOT NULL COMMENT '权限说明',
    permission_key  VARCHAR(100) NOT NULL COMMENT '操作权限码',
    status          TINYINT      NOT NULL DEFAULT 1 COMMENT '权限状态，1 启用，0 禁用',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_permission_key (permission_key),
    KEY idx_permission_menu_id (menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='操作权限';

CREATE TABLE role_permission (
    id            BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联 ID',
    role_id       BIGINT NOT NULL COMMENT '角色 ID',
    permission_id BIGINT NOT NULL COMMENT '权限 ID',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission (role_id, permission_id),
    KEY idx_role_permission_permission (permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='角色与操作权限关联';

-- 每篇文章最多归属一个分类，可关联多个标签。分类和标签均可为空。
-- 名称和 slug 各自在本表内唯一。隐藏项仍占用名称和 slug。
-- 删除后，名称和 slug 可以重新使用。
CREATE TABLE category (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '分类 ID',
    category_name VARCHAR(64)  NOT NULL COMMENT '分类名称',
    slug          VARCHAR(128) NOT NULL COMMENT '分类网址别名',
    order_num     INT          NOT NULL DEFAULT 0 COMMENT '显示顺序，数值越小越靠前',
    is_visible    TINYINT      NOT NULL DEFAULT 1 COMMENT '是否显示，1 显示，0 隐藏',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_name (category_name),
    UNIQUE KEY uk_category_slug (slug),
    KEY idx_category_visible_order (is_visible, order_num, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章分类';

CREATE TABLE tag (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '标签 ID',
    tag_name    VARCHAR(64)  NOT NULL COMMENT '标签名称',
    slug        VARCHAR(128) NOT NULL COMMENT '标签网址别名',
    order_num   INT          NOT NULL DEFAULT 0 COMMENT '显示顺序，数值越小越靠前',
    is_visible  TINYINT      NOT NULL DEFAULT 1 COMMENT '是否显示，1 显示，0 隐藏',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tag_name (tag_name),
    UNIQUE KEY uk_tag_slug (slug),
    KEY idx_tag_visible_order (is_visible, order_num, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章标签';

-- 文章列表、归档和标题搜索不读取正文。前台仅展示已发布、未回收且读者有权查看的文章。
-- 作者修改已发布内容时立即转为草稿或待审核，审核通过或直接发布后才重新展示。
CREATE TABLE article (
    id              BIGINT          NOT NULL AUTO_INCREMENT COMMENT '文章 ID',
    author_id       BIGINT          NOT NULL COMMENT '作者用户 ID',
    category_id     BIGINT          DEFAULT NULL COMMENT '分类 ID，空表示未分类',
    title           VARCHAR(255)    NOT NULL COMMENT '标题',
    slug            VARCHAR(191)    NOT NULL COMMENT '文章网址别名，回收期间保留',
    summary         VARCHAR(500)    DEFAULT NULL COMMENT '文章摘要',
    cover           VARCHAR(512)    DEFAULT NULL COMMENT '封面 OSS 对象键',
    article_type    TINYINT         NOT NULL DEFAULT 1 COMMENT '1 原创，2 转载，3 翻译',
    original_author VARCHAR(128)    DEFAULT NULL COMMENT '原作者',
    source_url      VARCHAR(2048)   DEFAULT NULL COMMENT '原文链接',
    status          TINYINT         NOT NULL DEFAULT 0 COMMENT '0 草稿，1 待审核，2 已发布，3 已驳回，4 已下架',
    reject_reason   VARCHAR(500)    DEFAULT NULL COMMENT '本次审核驳回原因，重新提交时清空',
    visibility      TINYINT         NOT NULL DEFAULT 0 COMMENT '0 公开，1 登录可见，2 私密（作者和管理员可见）',
    is_top          TINYINT         NOT NULL DEFAULT 0 COMMENT '是否置顶，1 是，0 否',
    allow_comment   TINYINT         NOT NULL DEFAULT 1 COMMENT '是否允许评论，1 是，0 否',
    visit_count     BIGINT          NOT NULL DEFAULT 0 COMMENT '阅读量',
    publish_time    DATETIME        DEFAULT NULL COMMENT '首次发布时间，重新发布时保留',
    first_public_time DATETIME      DEFAULT NULL COMMENT '首次公开发布时间，用于区分首次发布为私密或登录可见的文章',
    trash_time      DATETIME        DEFAULT NULL COMMENT '移入回收站时间，空表示未回收',
    purge_time      DATETIME        DEFAULT NULL COMMENT '回收站保留期到期时间，空表示不自动删除',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次保存稿件的时间，审核、上下架、回收、恢复和阅读不修改',
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_slug (slug),
    KEY idx_article_public (status, trash_time, visibility, is_top, publish_time, id),
    KEY idx_article_author (author_id, trash_time, update_time, id),
    KEY idx_article_category (category_id, status, trash_time, publish_time, id),
    KEY idx_article_purge (purge_time, id),
    CHECK (visit_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章主表';

-- 详情和编辑时按 article_id 读取正文。后端由 Markdown 渲染并过滤 HTML，
-- 每次保存时在同一事务写入主表、两份正文和标签关联。
CREATE TABLE article_content (
    article_id   BIGINT   NOT NULL COMMENT '文章 ID',
    content_md   LONGTEXT NOT NULL COMMENT 'Markdown 原文',
    content_html LONGTEXT NOT NULL COMMENT '后端渲染并过滤后的 HTML',
    PRIMARY KEY (article_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章正文';

-- 删除标签时先清理文章与该标签的关联，保留文章。
CREATE TABLE article_tag (
    id         BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联 ID',
    article_id BIGINT NOT NULL COMMENT '文章 ID',
    tag_id     BIGINT NOT NULL COMMENT '标签 ID',
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_tag (article_id, tag_id),
    KEY idx_article_tag_tag (tag_id, article_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章与标签关联';

-- 主评论的 root_id、reply_id 都为空。回复按 root_id 平铺，按 reply_id 追踪实际回复关系。
-- 后端只接受直接回复目标，校验同篇文章后推导 root_id。删除时沿 reply_id 找出该评论的所有下级回复。
CREATE TABLE article_comment (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '评论 ID',
    article_id  BIGINT   NOT NULL COMMENT '所属文章 ID',
    user_id     BIGINT   NOT NULL COMMENT '发表评论或回复的登录用户 ID',
    root_id     BIGINT   DEFAULT NULL COMMENT '所属主评论 ID',
    reply_id    BIGINT   DEFAULT NULL COMMENT '直接回复的评论 ID，可指向主评论或另一条回复',
    content     VARCHAR(2000) NOT NULL COMMENT '评论或回复正文',
    status      TINYINT  NOT NULL DEFAULT 0 COMMENT '0 待审核，1 已通过',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发表时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_comment_thread (article_id, root_id, status, create_time, id),
    KEY idx_comment_reply (article_id, reply_id),
    KEY idx_comment_review (status, create_time, id),
    KEY idx_comment_user (user_id, create_time, id),
    CHECK (status IN (0, 1)),
    CHECK ((root_id IS NULL AND reply_id IS NULL) OR (root_id IS NOT NULL AND reply_id IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章评论与回复';

-- 仅保留当前有效的文章点赞。取消时删除对应行，再次点赞时记录新的点赞时间。
CREATE TABLE article_like (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '点赞 ID',
    article_id  BIGINT   NOT NULL COMMENT '文章 ID',
    user_id     BIGINT   NOT NULL COMMENT '点赞的登录用户 ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_like (article_id, user_id),
    KEY idx_article_like_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='文章点赞';

-- 留言板独立于文章。只有主留言设置公开或私密，所有回复的可见范围由主留言决定。
CREATE TABLE guestbook_message (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '留言或回复 ID',
    user_id     BIGINT   NOT NULL COMMENT '留言人或回复管理员的用户 ID',
    root_id     BIGINT   DEFAULT NULL COMMENT '所属主留言 ID，主留言为空',
    reply_id    BIGINT   DEFAULT NULL COMMENT '直接回复的留言或回复 ID，主留言为空',
    content     VARCHAR(2000) NOT NULL COMMENT '留言或回复内容',
    is_private  TINYINT  DEFAULT NULL COMMENT '主留言 0 公开，1 私密，回复留空并继承主留言',
    status      TINYINT  NOT NULL DEFAULT 0 COMMENT '0 待审核，1 已通过',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发表时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_guestbook_message_thread (root_id, status, create_time, id),
    KEY idx_guestbook_message_reply (reply_id),
    KEY idx_guestbook_message_user (user_id, create_time, id),
    CHECK (status IN (0, 1)),
    CHECK ((root_id IS NULL AND reply_id IS NULL AND is_private IS NOT NULL AND is_private IN (0, 1))
        OR (root_id IS NOT NULL AND reply_id IS NOT NULL AND is_private IS NULL AND status = 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='留言板与管理员回复';

-- 友链分组可为空。删除分组或申请账号后保留友链，联系邮箱仅从申请账号读取。
CREATE TABLE friend_link_group (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '分组 ID',
    name        VARCHAR(64) NOT NULL COMMENT '分组名称',
    order_num   INT         NOT NULL DEFAULT 0 COMMENT '分组顺序，数值越小越靠前',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_friend_link_group_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='友链分组';

CREATE TABLE friend_link (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '友链 ID',
    user_id     BIGINT        DEFAULT NULL COMMENT '申请人 ID，管理员直接添加或申请账号删除后为空',
    group_id    BIGINT        DEFAULT NULL COMMENT '所属分组 ID，空表示未分组',
    name        VARCHAR(100)  NOT NULL COMMENT '网站名称',
    url         VARCHAR(2048) NOT NULL COMMENT '网站地址',
    description VARCHAR(500)  DEFAULT NULL COMMENT '网站简介',
    logo        VARCHAR(2048) DEFAULT NULL COMMENT '友链 Logo 对象键或 HTTP(S) 地址',
    status      TINYINT       NOT NULL DEFAULT 0 COMMENT '0 待审核，1 已通过',
    is_visible  TINYINT       NOT NULL DEFAULT 1 COMMENT '是否展示已通过的友链，1 显示，0 隐藏',
    order_num   INT           NOT NULL DEFAULT 0 COMMENT '组内顺序，数值越小越靠前',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_friend_link_user (user_id),
    KEY idx_friend_link_group (group_id, order_num, id),
    KEY idx_friend_link_status (status, is_visible),
    CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='友情链接';

-- Blog 和 Home 共用 ID 为 1 的站点。开放开关只影响新增，审核开关决定新内容的初始状态。
-- 调整回收站保留期时只更新此行，不重算已回收文章的 purge_time。
CREATE TABLE site_setting (
    id                  BIGINT            NOT NULL COMMENT '站点 ID',
    site_name           VARCHAR(100)      NOT NULL COMMENT '网站名称',
    description         VARCHAR(500)      DEFAULT NULL COMMENT '网站简介',
    logo                VARCHAR(512)      DEFAULT NULL COMMENT '网站 Logo OSS 对象键',
    favicon             VARCHAR(512)      DEFAULT NULL COMMENT '浏览器图标 OSS 对象键',
    record_info         VARCHAR(255)      DEFAULT NULL COMMENT '网站备案信息',
    start_time          DATETIME          DEFAULT NULL COMMENT '实际建站时间',
    header_notification VARCHAR(255)      DEFAULT NULL COMMENT '顶部通知',
    sidebar_announcement VARCHAR(1000)    DEFAULT NULL COMMENT '侧栏公告',
    footer_copyright    VARCHAR(255)      DEFAULT NULL COMMENT '页脚版权信息',
    comment_enabled     TINYINT           NOT NULL DEFAULT 1 COMMENT '允许新增文章评论和回复，1 开启，0 关闭',
    guestbook_enabled   TINYINT           NOT NULL DEFAULT 1 COMMENT '允许新增留言和回复，1 开启，0 关闭',
    link_apply_enabled  TINYINT           NOT NULL DEFAULT 1 COMMENT '允许用户申请友链，1 开启，0 关闭',
    comment_review      TINYINT           NOT NULL DEFAULT 1 COMMENT '文章评论和回复审核，1 开启，0 关闭，管理员回复免审',
    guestbook_review    TINYINT           NOT NULL DEFAULT 1 COMMENT '主留言审核，1 开启，0 关闭，管理员回复免审',
    article_trash_days  SMALLINT UNSIGNED NOT NULL DEFAULT 7 COMMENT '新移入回收站的文章保留天数，0 关闭自动清理',
    login_log_retention_days     SMALLINT UNSIGNED NOT NULL DEFAULT 90 COMMENT '登录日志保留天数，0 关闭自动清理',
    operation_log_retention_days SMALLINT UNSIGNED NOT NULL DEFAULT 90 COMMENT '操作日志保留天数，0 关闭自动清理',
    create_time         DATETIME          NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time         DATETIME          NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='站点设置';

-- 每个站点一份公开资料，独立于登录账号。
CREATE TABLE owner_profile (
    site_id         BIGINT       NOT NULL COMMENT '站点 ID',
    nickname        VARCHAR(64)  DEFAULT NULL COMMENT '站长公开昵称',
    avatar          VARCHAR(512) DEFAULT NULL COMMENT '站长头像 OSS 对象键',
    intro           VARCHAR(500) DEFAULT NULL COMMENT '站长个人简介',
    card_background VARCHAR(512) DEFAULT NULL COMMENT '资料卡背景图 OSS 对象键',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='站长公开资料';

-- Home、Blog、CV 共用同一组社交链接。仅保存站长主动公开的联系方式，与登录绑定无关。
CREATE TABLE social_link (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '社交链接 ID',
    name         VARCHAR(64)   NOT NULL COMMENT '平台或链接名称',
    icon_type    TINYINT       NOT NULL DEFAULT 1 COMMENT '1 前端内置图标，2 自定义图片',
    icon         VARCHAR(512)  NOT NULL COMMENT '内置图标名称或自定义图标 OSS 对象键',
    action_type  TINYINT       NOT NULL COMMENT '1 打开网址，2 发送邮件，3 展示二维码，4 复制账号',
    action_value VARCHAR(2048) NOT NULL COMMENT '按动作保存网址、公开邮箱、二维码 OSS 对象键或账号文本',
    order_num    INT           NOT NULL DEFAULT 0 COMMENT '显示顺序，数值越小越靠前',
    is_visible   TINYINT       NOT NULL DEFAULT 1 COMMENT '三端是否展示，1 显示，0 隐藏',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_social_link_visible_order (is_visible, order_num, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='站长社交链接';

-- 经历类型由管理员维护。先建立类型，再添加经历，类型和类型内的经历分别排序。
CREATE TABLE experience_type (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '经历类型 ID',
    name        VARCHAR(64) NOT NULL COMMENT '类型名称',
    order_num   INT         NOT NULL DEFAULT 0 COMMENT '类型显示顺序，数值越小越靠前',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_experience_type_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='简历经历类型';

-- 保存时校验结束日期不早于开始日期。
CREATE TABLE experience (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '经历 ID',
    type_id      BIGINT        NOT NULL COMMENT '经历类型 ID',
    title        VARCHAR(200)  NOT NULL COMMENT '标题，如学校、公司或项目名称',
    subtitle     VARCHAR(200)  DEFAULT NULL COMMENT '副标题，如专业、职位或项目角色',
    logo         VARCHAR(512)  DEFAULT NULL COMMENT 'Logo 的 OSS 对象键',
    content_md   TEXT          DEFAULT NULL COMMENT 'Markdown 详情',
    content_html MEDIUMTEXT    DEFAULT NULL COMMENT '后端渲染并过滤后的 HTML 详情',
    external_url VARCHAR(2048) DEFAULT NULL COMMENT '可选外部链接',
    start_date   DATE          NOT NULL COMMENT '开始日期',
    end_date     DATE          DEFAULT NULL COMMENT '结束日期，空表示至今',
    order_num    INT           NOT NULL DEFAULT 0 COMMENT '类型内显示顺序，数值越小越靠前',
    is_visible   TINYINT       NOT NULL DEFAULT 1 COMMENT '是否在 CV 展示，1 显示，0 隐藏',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_experience_type_visible_order (type_id, is_visible, order_num, id),
    CHECK (end_date IS NULL OR end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='简历经历';

-- 技能分组与经历类型独立维护。每项技能属于一个分组，分组和组内技能分别排序。
CREATE TABLE skill_group (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '技能分组 ID',
    name        VARCHAR(64) NOT NULL COMMENT '分组名称',
    order_num   INT         NOT NULL DEFAULT 0 COMMENT '分组显示顺序，数值越小越靠前',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_skill_group_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='简历技能分组';

-- 熟练度为 0 到 100 的整数。内置图标保存名称，自定义图片只接受登记为 SKILL_ICON 的对象键。
CREATE TABLE skill (
    id          BIGINT           NOT NULL AUTO_INCREMENT COMMENT '技能 ID',
    group_id    BIGINT           NOT NULL COMMENT '所属技能分组 ID',
    name        VARCHAR(64)      NOT NULL COMMENT '技能名称',
    description VARCHAR(500)     DEFAULT NULL COMMENT '技能说明',
    proficiency TINYINT UNSIGNED NOT NULL COMMENT '熟练度百分比，0 到 100',
    icon_type   TINYINT          NOT NULL DEFAULT 1 COMMENT '1 前端内置图标，2 自定义图片',
    icon        VARCHAR(512)     NOT NULL COMMENT '内置图标名称或自定义图标 OSS 对象键',
    order_num   INT              NOT NULL DEFAULT 0 COMMENT '组内显示顺序，数值越小越靠前',
    is_visible  TINYINT          NOT NULL DEFAULT 1 COMMENT '是否在 CV 展示，1 显示，0 隐藏',
    create_time DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_skill_group_visible_order (group_id, is_visible, order_num, id),
    CHECK (proficiency BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='简历技能';

-- 每个登录用户一份订阅偏好。订阅和投递均使用账号当前已验证的邮箱。
-- 用户退订与后台暂停独立，恢复其中一项不会撤销另一项。
CREATE TABLE subscription (
    user_id                BIGINT   NOT NULL COMMENT '订阅用户 ID',
    notify_article         TINYINT  NOT NULL COMMENT '新文章通知，1 接收，0 关闭',
    notify_comment_reply   TINYINT  NOT NULL COMMENT '评论回复通知，1 接收，0 关闭',
    notify_guestbook_reply TINYINT  NOT NULL COMMENT '留言回复通知，1 接收，0 关闭',
    is_subscribed          TINYINT  NOT NULL DEFAULT 1 COMMENT '用户订阅状态，1 已订阅，0 已退订',
    is_disabled            TINYINT  NOT NULL DEFAULT 0 COMMENT '管理员暂停投递，1 暂停，0 正常',
    subscribe_time         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次订阅时间',
    unsubscribe_time       DATETIME DEFAULT NULL COMMENT '最近一次退订时间，重新订阅时保留',
    create_time            DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time            DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (user_id),
    KEY idx_subscription_article (is_subscribed, is_disabled, notify_article, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='邮件订阅及通知偏好';

-- 浏览器随机标识只用于统计，登录身份取自服务端会话。在线人数在单实例内存中按站点和浏览器标识去重。
CREATE TABLE visitor (
    id               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '访客 ID',
    visitor_key      CHAR(36)    CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '浏览器持久化的随机 UUID',
    last_ip          VARCHAR(45) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '服务端取得并规范化的最近访问 IP',
    first_visit_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次访问时间',
    last_visit_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近访问时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_visitor_key (visitor_key),
    KEY idx_visitor_last_visit (last_visit_time, id),
    KEY idx_visitor_last_ip (last_ip)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='访客';

-- 每次打开页面写一条记录，保留访问时的地区和设备信息。原始 IP 只在访客表保存最近一次。
CREATE TABLE page_view (
    id             BIGINT                    NOT NULL AUTO_INCREMENT COMMENT '访问记录 ID',
    site           ENUM('BLOG', 'HOME', 'CV') NOT NULL COMMENT '访问站点',
    visitor_id     BIGINT                    NOT NULL COMMENT '访客 ID',
    user_id        BIGINT                    DEFAULT NULL COMMENT '本次访问的登录用户 ID，匿名为空',
    article_id     BIGINT                    DEFAULT NULL COMMENT '文章详情对应的文章 ID，其他页面为空',
    page_path      VARCHAR(1024)             NOT NULL COMMENT '页面路径，去掉查询参数和片段',
    referrer_host  VARCHAR(253)              DEFAULT NULL COMMENT '来源域名，直接访问或来源未知时为空',
    country        VARCHAR(64)               DEFAULT NULL COMMENT '国家或地区',
    province       VARCHAR(64)               DEFAULT NULL COMMENT '省份',
    city           VARCHAR(64)               DEFAULT NULL COMMENT '城市',
    browser        VARCHAR(64)               DEFAULT NULL COMMENT '浏览器名称',
    device_type    VARCHAR(32)               DEFAULT NULL COMMENT '设备类型，如电脑、手机、平板',
    view_time      DATETIME                  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '访问时间',
    PRIMARY KEY (id),
    KEY idx_page_view_site_time (site, view_time, visitor_id),
    KEY idx_page_view_time (view_time, id),
    KEY idx_page_view_visitor (visitor_id, view_time),
    KEY idx_page_view_user (user_id, view_time),
    KEY idx_page_view_article (article_id, view_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='页面访问记录';

-- 封禁规则按 IP 地址匹配，访客更换网络后按新地址判断。
CREATE TABLE ip_block (
    ip_address  VARBINARY(16) NOT NULL COMMENT '网络字节序，IPv4 和 IPv4 映射地址存 4 字节，IPv6 存 16 字节',
    reason      VARCHAR(255)  DEFAULT NULL COMMENT '封禁原因',
    expire_time DATETIME      DEFAULT NULL COMMENT '到期时间，空表示永久封禁',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (ip_address),
    KEY idx_ip_block_expire (expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='IP 封禁规则';

-- 日志保留事件发生时的用户 ID，删除账号或业务记录不影响日志。查看审计原文需具备相应权限。
-- 不记录密码、验证码、令牌、原始异常、完整请求体或响应体。
CREATE TABLE login_log (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '登录日志 ID',
    user_id        BIGINT       DEFAULT NULL COMMENT '登录用户 ID，失败时无法识别用户则为空',
    login_entry    VARCHAR(32)  NOT NULL COMMENT '服务端按登录接口记录入口，BLOG 或 ADMIN',
    login_method   VARCHAR(32)  NOT NULL COMMENT '登录方式，USERNAME、EMAIL、GITHUB 或 GITEE',
    success        TINYINT      NOT NULL COMMENT '登录结果，1 成功，0 失败',
    failure_reason VARCHAR(255) DEFAULT NULL COMMENT '业务失败原因原文，成功时为空',
    ip_address     VARCHAR(45)  NOT NULL COMMENT '登录 IP',
    region         VARCHAR(192) DEFAULT NULL COMMENT '登录地区',
    browser        VARCHAR(64)  DEFAULT NULL COMMENT '浏览器名称',
    device_type    VARCHAR(32)  DEFAULT NULL COMMENT '设备类型',
    login_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
    PRIMARY KEY (id),
    KEY idx_login_log_time (login_time, id),
    KEY idx_login_log_user (user_id, login_time),
    KEY idx_login_log_entry (login_entry, success, login_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='登录日志';

CREATE TABLE operation_log (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '操作日志 ID',
    user_id        BIGINT       NOT NULL COMMENT '后台操作人 ID',
    action         VARCHAR(64)  NOT NULL COMMENT '操作类型的中文名称，如新增、编辑、设置角色、设置菜单、设置权限',
    target_type    VARCHAR(64)  NOT NULL COMMENT '操作对象类型，如文章、角色、IP 封禁规则',
    target_id      VARCHAR(128) DEFAULT NULL COMMENT '目标标识，支持数字 ID 或 IP，批量操作可为空',
    success        TINYINT      NOT NULL COMMENT '操作结果，1 成功，0 失败',
    failure_reason VARCHAR(255) DEFAULT NULL COMMENT '业务失败原因原文，成功时为空',
    ip_address     VARCHAR(45)  NOT NULL COMMENT '操作人 IP',
    operation_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_operation_log_time (operation_time, id),
    KEY idx_operation_log_user (user_id, operation_time),
    KEY idx_operation_log_target (target_type, target_id, operation_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='后台写操作日志';

-- 一个上传成功的 OSS 对象对应一条记录。用途和业务 ID 只反映上传当时的来源。
-- 业务表直接保存对象键，删除文件不修改业务记录。
CREATE TABLE `file` (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '文件 ID',
    object_key    VARCHAR(512) COLLATE utf8mb4_bin NOT NULL COMMENT '当前 OSS 桶内的唯一对象键，区分大小写',
    original_name VARCHAR(255) NOT NULL COMMENT '上传时的原始文件名，不含本地路径',
    stored_name   VARCHAR(255) NOT NULL COMMENT '上传后的存储文件名，取对象键最后一段，含扩展名、不含目录',
    mime_type     VARCHAR(100) NOT NULL COMMENT '文件媒体类型，如 image/webp',
    size_bytes    BIGINT       NOT NULL COMMENT '文件大小，单位为字节',
    purpose       VARCHAR(32)  NOT NULL COMMENT '上传用途，保存服务端 UploadEnum 枚举名，如 USER_AVATAR、SITE_LOGO',
    business_id   BIGINT       DEFAULT NULL COMMENT '上传时对应的记录 ID，如文章 ID 或头像所属用户 ID，未知时为空',
    uploader_id   BIGINT       NOT NULL COMMENT '实际上传人 ID，取自登录会话，账号删除后保留原值',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_file_object_key (object_key),
    KEY idx_file_time (create_time, id),
    KEY idx_file_purpose_time (purpose, create_time, id),
    CHECK (size_bytes >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci COMMENT='OSS 上传文件';

-- 初始设置、角色、菜单和权限
START TRANSACTION;

-- 站点与独立的站长资料卡共用固定 ID，站长资料不关联登录账号。
INSERT INTO site_setting (id, site_name) VALUES (1, 'DriftingLeaves');
INSERT INTO owner_profile (site_id) VALUES (1);

INSERT INTO `role` (role_name, role_key, order_num) VALUES
    ('管理员', 'ADMIN', 1),
    ('作者', 'AUTHOR', 2),
    ('普通用户', 'USER', 3);

-- 目录展开子菜单，页面显示面包屑。文章和评论在各自的管理页审核。
INSERT INTO menu (id, parent_id, title, name, path, component, redirect, icon, hide_in_breadcrumb, hide_children_in_menu, order_num) VALUES
    (1, NULL, '后台首页', 'Dashboard', '/dashboard', '/dashboard', NULL, 'HomeOutlined', 1, 0, 1),
    (2, NULL, '系统管理', 'System', '/system', 'RouteView', '/system/user', 'SettingOutlined', 0, 0, 2),
    (3, NULL, '内容管理', 'Content', '/content', 'RouteView', '/content/article', 'FolderOutlined', 0, 0, 3),
    (4, NULL, '简历管理', 'Cv', '/cv', 'RouteView', '/cv/experience', 'IdcardOutlined', 0, 0, 4),
    (5, NULL, '访问管理', 'Traffic', '/traffic', 'RouteView', '/traffic/statistics', 'BarChartOutlined', 0, 0, 5),
    (6, NULL, '日志管理', 'Log', '/log', 'RouteView', '/log/login', 'FileSearchOutlined', 0, 0, 6),
    (21, 2, '用户管理', 'SystemUser', '/system/user', '/system/user', NULL, 'UserOutlined', 0, 0, 1),
    (22, 2, '角色管理', 'SystemRole', '/system/role', '/system/role', NULL, 'TeamOutlined', 0, 0, 2),
    (23, 2, '权限管理', 'SystemPermission', '/system/permission', '/system/permission', NULL, 'KeyOutlined', 0, 0, 3),
    (24, 2, '菜单管理', 'SystemMenu', '/system/menu', '/system/menu', NULL, 'MenuOutlined', 0, 0, 4),
    (25, 2, '站点设置', 'WebsiteSettings', '/system/website', '/system/website', NULL, 'SettingOutlined', 0, 0, 5),
    (26, 2, '社交链接', 'SocialLink', '/system/social-link', '/system/social-link', NULL, 'ShareAltOutlined', 0, 0, 6),
    (27, 2, '邮件订阅', 'Subscription', '/system/subscription', '/system/subscription', NULL, 'MailOutlined', 0, 0, 7),
    (28, 2, '文件管理', 'FileManagement', '/system/file', '/system/file', NULL, 'FolderOpenOutlined', 0, 0, 8),
    (31, 3, '文章管理', 'ContentArticle', '/content/article', '/content/article', NULL, 'FileTextOutlined', 0, 0, 1),
    (32, 3, '评论管理', 'ContentComment', '/content/comment', '/content/comment', NULL, 'CommentOutlined', 0, 0, 2),
    (33, 3, '分类管理', 'ContentCategory', '/content/category', '/content/category', NULL, 'FolderOpenOutlined', 0, 0, 3),
    (34, 3, '标签管理', 'ContentTag', '/content/tag', '/content/tag', NULL, 'TagsOutlined', 0, 0, 4),
    (35, 3, '留言管理', 'ContentLeaveWord', '/content/leave-word', '/content/leave-word', NULL, 'MessageOutlined', 0, 0, 5),
    (36, 3, '友链管理', 'ContentFriendLink', '/content/friend-link', '/content/friend-link', NULL, 'LinkOutlined', 0, 0, 6),
    (41, 4, '经历管理', 'CvExperience', '/cv/experience', '/cv/experience', NULL, 'ProfileOutlined', 0, 0, 1),
    (42, 4, '技能管理', 'CvSkill', '/cv/skill', '/cv/skill', NULL, 'ToolOutlined', 0, 0, 2),
    (51, 5, '访问统计', 'TrafficStatistics', '/traffic/statistics', '/traffic/statistics', NULL, 'LineChartOutlined', 0, 0, 1),
    (52, 5, '访客管理', 'TrafficVisitor', '/traffic/visitor', '/traffic/visitor', NULL, 'TeamOutlined', 0, 0, 2),
    (61, 6, '登录日志', 'LoginLog', '/log/login', '/log/login', NULL, 'LoginOutlined', 0, 0, 1),
    (62, 6, '操作日志', 'OperationLog', '/log/operation', '/log/operation', NULL, 'HistoryOutlined', 0, 0, 2);

-- 浏览和筛选共用列表权限，带 :own 的权限仅允许查询本人范围内的数据。
INSERT INTO permission (menu_id, permission_key, permission_desc) VALUES
    (1, 'admin:access', '进入后台'),

    (21, 'system:user:list', '用户列表'),
    (21, 'system:user:details', '用户详情'),
    (21, 'system:user:add', '新增用户'),
    (21, 'system:user:update', '编辑用户'),
    (21, 'system:user:status:update', '启停用户'),
    (21, 'system:user:delete', '删除用户'),
    (21, 'system:user:role:add', '分配用户角色'),
    (21, 'system:user:role:delete', '撤销用户角色'),

    (22, 'system:role:list', '角色列表'),
    (22, 'system:role:details', '角色详情'),
    (22, 'system:role:add', '新增角色'),
    (22, 'system:role:update', '编辑角色'),
    (22, 'system:role:status:update', '启停角色'),
    (22, 'system:role:delete', '删除角色'),
    (22, 'system:role:menu:assign', '分配或撤销角色菜单'),

    (23, 'system:permission:list', '权限列表'),
    (23, 'system:permission:details', '权限详情'),
    (23, 'system:permission:add', '新增权限'),
    (23, 'system:permission:update', '编辑权限'),
    (23, 'system:permission:status:update', '启停权限'),
    (23, 'system:permission:delete', '删除权限'),
    (23, 'system:permission:role:add', '授予角色权限'),
    (23, 'system:permission:role:delete', '撤销角色权限'),

    (24, 'system:menu:list', '菜单列表'),
    (24, 'system:menu:details', '菜单详情'),
    (24, 'system:menu:add', '新增菜单'),
    (24, 'system:menu:update', '编辑菜单'),
    (24, 'system:menu:status:update', '启停菜单'),
    (24, 'system:menu:delete', '删除菜单'),

    (25, 'system:website:details', '查看站点设置'),
    (25, 'system:website:update', '编辑网站资料和公告'),
    (25, 'system:website:owner:update', '编辑站长公开资料'),
    (25, 'system:website:feature:update', '设置评论、留言和友链申请开放状态'),
    (25, 'system:website:review:update', '设置文章评论和留言审核开关'),
    (25, 'system:website:log-retention:update', '设置登录和操作日志保留天数'),

    (26, 'system:social-link:list', '社交链接列表'),
    (26, 'system:social-link:details', '社交链接详情'),
    (26, 'system:social-link:add', '新增社交链接'),
    (26, 'system:social-link:update', '编辑社交链接'),
    (26, 'system:social-link:sort', '调整社交链接顺序'),
    (26, 'system:social-link:visible', '显示或隐藏社交链接'),
    (26, 'system:social-link:delete', '删除社交链接'),

    (27, 'system:subscription:list', '订阅列表'),
    (27, 'system:subscription:details', '查看订阅详情'),
    (27, 'system:subscription:status:update', '暂停或恢复邮件投递'),
    (27, 'system:subscription:delete', '删除订阅记录'),

    (31, 'blog:article:list:own', '本人文章列表'),
    (31, 'blog:article:details:own', '查看本人文章详情及审核进度'),
    (31, 'blog:article:add', '新增本人文章'),
    (31, 'blog:article:options', '文章编辑页选用已有的可见分类和标签'),
    (31, 'blog:article:update:own', '修改本人文章'),
    (31, 'blog:article:submit', '提交本人文章审核'),
    (31, 'blog:article:trash:own', '将本人文章移入回收站'),
    (31, 'blog:article:restore:own', '将本人回收站文章恢复为草稿'),
    (31, 'blog:article:list', '全部文章列表'),
    (31, 'blog:article:details', '查看任意文章详情'),
    (31, 'blog:article:update', '编辑任意文章'),
    (31, 'blog:article:review', '审核文章'),
    (31, 'blog:article:publish', '直接发布文章'),
    (31, 'blog:article:offline', '下架文章'),
    (31, 'blog:article:trash', '将任意文章移入回收站'),
    (31, 'blog:article:restore', '将任意回收站文章恢复为草稿'),
    (31, 'blog:article:delete', '永久删除回收站文章'),
    (31, 'blog:article:trash:config', '设置回收站保留天数'),

    (32, 'blog:comment:list:own', '查看本人文章下已通过的评论'),
    (32, 'blog:comment:reply:own', '回复本人文章下已通过的评论，按站点设置审核'),
    (32, 'blog:comment:progress:own', '查看本人回复的审核进度'),
    (32, 'blog:comment:list', '全部评论列表'),
    (32, 'blog:comment:details', '查看任意评论详情'),
    (32, 'blog:comment:reply', '后台免审回复可读文章下已通过的评论和回复'),
    (32, 'blog:comment:review', '批量通过待审评论和回复'),
    (32, 'blog:comment:delete', '删除评论及其全部下级回复'),

    (33, 'blog:category:list', '分类列表'),
    (33, 'blog:category:details', '分类详情'),
    (33, 'blog:category:add', '新增分类'),
    (33, 'blog:category:update', '编辑分类'),
    (33, 'blog:category:sort', '调整分类顺序'),
    (33, 'blog:category:visible', '显示或隐藏分类'),
    (33, 'blog:category:delete', '删除分类'),

    (34, 'blog:tag:list', '标签列表'),
    (34, 'blog:tag:details', '标签详情'),
    (34, 'blog:tag:add', '新增标签'),
    (34, 'blog:tag:update', '编辑标签'),
    (34, 'blog:tag:sort', '调整标签顺序'),
    (34, 'blog:tag:visible', '显示或隐藏标签'),
    (34, 'blog:tag:delete', '删除标签'),

    (35, 'blog:leave-word:list', '留言列表'),
    (35, 'blog:leave-word:details', '查看留言和回复详情'),
    (35, 'blog:leave-word:review', '批量通过待审主留言'),
    (35, 'blog:leave-word:reply', '管理员免审回复留言'),
    (35, 'blog:leave-word:delete', '删除留言或回复及其全部下级回复'),

    (36, 'blog:link:list', '友链列表'),
    (36, 'blog:link:details', '查看友链详情及申请人联系邮箱'),
    (36, 'blog:link:add', '直接添加友链'),
    (36, 'blog:link:update', '编辑友链及所属分组'),
    (36, 'blog:link:review', '审核友链申请'),
    (36, 'blog:link:sort', '调整友链顺序'),
    (36, 'blog:link:visible', '显示或隐藏友链'),
    (36, 'blog:link:delete', '删除友链'),
    (36, 'blog:link:group:list', '友链分组列表'),
    (36, 'blog:link:group:add', '新增友链分组'),
    (36, 'blog:link:group:update', '编辑友链分组'),
    (36, 'blog:link:group:sort', '调整友链分组顺序'),
    (36, 'blog:link:group:delete', '删除友链分组'),

    (41, 'cv:experience:list', '经历列表'),
    (41, 'cv:experience:details', '经历详情'),
    (41, 'cv:experience:add', '新增经历'),
    (41, 'cv:experience:update', '编辑经历'),
    (41, 'cv:experience:sort', '调整经历顺序'),
    (41, 'cv:experience:visible', '显示或隐藏经历'),
    (41, 'cv:experience:delete', '删除经历'),
    (41, 'cv:experience:type:list', '经历类型列表'),
    (41, 'cv:experience:type:add', '新增经历类型'),
    (41, 'cv:experience:type:update', '编辑经历类型'),
    (41, 'cv:experience:type:sort', '调整经历类型顺序'),
    (41, 'cv:experience:type:delete', '删除经历类型'),

    (42, 'cv:skill:list', '技能列表'),
    (42, 'cv:skill:details', '技能详情'),
    (42, 'cv:skill:add', '新增技能'),
    (42, 'cv:skill:update', '编辑技能及所属分组'),
    (42, 'cv:skill:sort', '调整组内技能顺序'),
    (42, 'cv:skill:visible', '显示或隐藏技能'),
    (42, 'cv:skill:delete', '删除技能'),
    (42, 'cv:skill:group:list', '技能分组列表'),
    (42, 'cv:skill:group:add', '新增技能分组'),
    (42, 'cv:skill:group:update', '编辑技能分组'),
    (42, 'cv:skill:group:sort', '调整技能分组顺序'),
    (42, 'cv:skill:group:delete', '删除技能分组'),

    (51, 'traffic:statistics:view', '查看分站访问统计及文章排行'),
    (51, 'traffic:statistics:online', '查看在线人数'),
    (51, 'traffic:page-view:list', '查看页面访问记录'),
    (51, 'traffic:page-view:clear', '清理页面访问记录'),
    (52, 'traffic:visitor:list', '访客列表'),
    (52, 'traffic:visitor:details', '查看访客详情及最近访问 IP'),
    (52, 'traffic:visitor:block:list', '查看 IP 封禁列表'),
    (52, 'traffic:visitor:block', '封禁 IP'),
    (52, 'traffic:visitor:unblock', '解除 IP 封禁'),

    (61, 'log:login:list', '登录日志列表'),
    (61, 'log:login:details', '登录日志详情'),
    (62, 'log:operation:list', '操作日志列表'),
    (62, 'log:operation:details', '操作日志详情'),

    (28, 'system:file:list', '查询和筛选上传文件'),
    (28, 'system:file:preview', '预览上传文件'),
    (28, 'system:file:delete', '永久删除上传文件');

-- ADMIN 初始关联全部菜单和操作权限，后续按实际授权生效。USER 默认无后台权限。
INSERT INTO role_menu (role_id, menu_id)
SELECT `role`.id, menu.id
FROM `role` CROSS JOIN menu
WHERE `role`.role_key = 'ADMIN';

INSERT INTO role_permission (role_id, permission_id)
SELECT `role`.id, permission.id
FROM `role` CROSS JOIN permission
WHERE `role`.role_key = 'ADMIN';

-- 作者可见后台首页、内容管理目录及其文章和评论页面。
INSERT INTO role_menu (role_id, menu_id)
SELECT `role`.id, menu.id
FROM `role` CROSS JOIN menu
WHERE `role`.role_key = 'AUTHOR' AND menu.id IN (1, 3, 31, 32);

-- 后端须按登录用户校验文章归属。作者投稿须送审，修改已上线文章时立即下架，
-- 由管理员重新审核通过后展示。作者只能查看和回复本人文章下已通过的评论。
-- 作者回复遵循站点的评论审核设置，可单独查询本人回复的审核进度。
INSERT INTO role_permission (role_id, permission_id)
SELECT `role`.id, permission.id
FROM `role` CROSS JOIN permission
WHERE `role`.role_key = 'AUTHOR' AND permission.permission_key IN (
    'admin:access',
    'blog:article:list:own',
    'blog:article:details:own',
    'blog:article:add',
    'blog:article:options',
    'blog:article:update:own',
    'blog:article:submit',
    'blog:article:trash:own',
    'blog:article:restore:own',
    'blog:comment:list:own',
    'blog:comment:reply:own',
    'blog:comment:progress:own'
);

COMMIT;

-- 以下 SQL 示例不参与初始化。:参数 表示绑定值，:user_id 取自登录会话，:now 为操作时间。
-- 多表删除在同一事务内完成，校验或写入失败时回滚。
-- 关联写入前校验引用记录。批量写入整批提交，普通删除跳过缺失记录，文件逐个删除。
-- 接受删除和关联写入各自通过校验后同时成功的风险，可能留下失效关联或孤立回复。
-- ids 和排序 items 限 1 至 100 项，排序拒绝重复 ID。全量授权和文章标签数组可为空，去重后保存，不按批量上限截断。
-- 账号含 @ 时只匹配已验证邮箱，其他输入只匹配用户名。第三方按 source 和 uuid 识别，首次创建的账号密码为空。
-- 业务图片字段保留对象键，友链 logo 也可为外链。列表和详情的预览地址在返回时生成，不写入表中。

-- 博客注册、找回密码和个人中心
-- 图形码与邮箱码仅保存在 Redis。邮箱码按 REGISTER、RESET_PASSWORD、BIND_EMAIL 区分用途，换绑时额外校验当前博客用户 ID。
-- 1. REGISTER 验证成功后，在同一事务内创建启用账号并分配唯一的初始角色。
-- SELECT id FROM `role` WHERE role_key = 'USER' AND status = 1;
-- 普通用户角色不可用时终止注册。密码按原值计算 BCrypt 哈希，邮箱、用户名分别判重。
-- INSERT INTO `user` (username, nickname, email, email_verified_time, password_hash, status)
-- VALUES (:username, :nickname, :email, :now, :password_hash, 1);
-- INSERT INTO user_role (user_id, role_id) VALUES (:new_user_id, :user_role_id);

-- 2. 本人公开资料只更新昵称和简介。换绑和改密需重新登录同一账号。
-- UPDATE `user` SET nickname = :nickname, intro = :intro WHERE id = :user_id AND status = 1;
-- BIND_EMAIL 验证通过后保存目标地址和验证时间，保留订阅偏好。
-- UPDATE `user` SET email = :email, email_verified_time = :now WHERE id = :user_id AND status = 1;
-- UPDATE `user` SET password_hash = :new_password_hash WHERE id = :user_id AND status = 1;

-- 3. RESET_PASSWORD 仅匹配当前已验证邮箱。写入时再次核对邮箱和状态，防止并发换绑。
-- SELECT id FROM `user` WHERE email = :email AND email_verified_time IS NOT NULL AND status = 1;
-- UPDATE `user` SET password_hash = :new_password_hash
-- WHERE id = :id AND email = :email AND email_verified_time IS NOT NULL AND status = 1;
-- 修改或重置密码成功后，注销该用户的博客和后台会话。

-- 4. 第三方授权。state 和一次性授权码摘要仅存 Redis，平台令牌不入库。
-- 授权和回调在 Redis 中按 IP 分别计数，每 60 秒各最多 5 次。平台和用途共用同一入口的限额，超限不写登录日志。
-- LOGIN 按平台和稳定 ID 查找绑定。确认原账号身份时须匹配原用户 ID，未绑定不能自动注册。
-- SELECT id, user_id FROM user_oauth WHERE source = :source AND uuid = :uuid;
-- 已绑定时检查账号状态并复核绑定仍存在。普通首次登录沿用第 1 步的 USER 角色检查与分配，
-- 密码和邮箱均为空，用户名重复时生成新名称。账号、角色关联和绑定在同一事务内写入。
-- BIND 核验原会话、本人身份和账号状态后插入绑定，任一唯一索引冲突均拒绝。
-- INSERT INTO user_oauth (user_id, source, uuid) VALUES (:user_id, :source, :uuid);

-- 5. 解绑和清除密码按请求分别校验，请依次提交。无密码时解绑须排除目标平台，清除密码时检查所有已启用平台。
-- SELECT id, password_hash, status FROM `user` WHERE id = :user_id;
-- SELECT 1 FROM user_oauth WHERE user_id = :user_id AND source IN (:enabled_sources)
--   AND (:removed_source IS NULL OR source <> :removed_source) LIMIT 1;
-- 未保留可用登录方式时回滚。按请求只执行以下一项，清除密码后注销两端会话。
-- DELETE FROM user_oauth WHERE user_id = :user_id AND source = :removed_source;
-- UPDATE `user` SET password_hash = NULL WHERE id = :user_id;

-- 后台用户管理示例
-- 1. 列表按 ID 倒序。仅拼接已指定的条件，关键字先转义反斜杠、百分号和下划线，再在两端加 %，角色筛选包含停用角色。
-- SELECT id, username, nickname, email, email_verified_time, avatar, intro, status,
--        last_login_time, last_login_ip, last_login_location, create_time, update_time
-- FROM `user`
-- WHERE (username LIKE :keyword OR nickname LIKE :keyword OR email LIKE :keyword)
--   AND status = :status
--   AND EXISTS (SELECT 1 FROM user_role WHERE user_id = `user`.id AND role_id = :role_id)
-- ORDER BY id DESC LIMIT :page_size OFFSET :offset;

-- 2. 新建账号启用，邮箱未验证，无初始角色。用户名和非空邮箱分别由唯一索引判重。
-- 新选头像须已登记为 USER_AVATAR。密码为 8～20 个字符，保留首尾空白，按原值计算 BCrypt 哈希，编辑资料时不写密码和状态。
-- SELECT object_key, purpose FROM `file` WHERE object_key = :avatar;
-- INSERT INTO `user` (username, nickname, email, avatar, intro, password_hash, status)
-- VALUES (:username, :nickname, :email, :avatar, :intro, :password_hash, 1);
-- 邮箱变更或清空时同步清除验证时间，未变更时不更新这两列。
-- UPDATE `user` SET email = :email, email_verified_time = NULL WHERE id = :id;
-- 允许停用本人，停用后注销博客和后台会话。
-- UPDATE `user` SET status = :status WHERE id = :id;

-- 3. 设置角色时确认用户存在，比较去重后的角色列表，分别校验分配和撤销权限，只执行有变化的部分。
-- SELECT id FROM `user` WHERE id = :id;
-- SELECT role_id FROM user_role WHERE user_id = :id ORDER BY role_id;
-- SELECT id FROM `role` WHERE id IN (:added_ids);
-- INSERT INTO user_role (user_id, role_id) VALUES (:id, :role_id);
-- DELETE FROM user_role WHERE user_id = :id AND role_id IN (:removed_ids);
-- 本人角色也可清空。失去 admin:access 后，从下一次请求起无法进入后台。

-- 账号和权限删除示例
-- 1. 可删除本人及最后一个用户。:existing_ids 只取实际存在的用户 ID，空列表直接结束。
-- SELECT id FROM `user` WHERE id IN (:ids);
-- SELECT EXISTS (SELECT 1 FROM article WHERE author_id IN (:existing_ids))
--     OR EXISTS (SELECT 1 FROM article_comment WHERE user_id IN (:existing_ids))
--     OR EXISTS (SELECT 1 FROM guestbook_message WHERE user_id IN (:existing_ids)) AS has_content;
-- 有文章（含回收站）、评论或留言时整批不删除。保留日志和文件原有的用户 ID，提交后注销两端会话。
-- DELETE FROM user_oauth WHERE user_id IN (:existing_ids);
-- DELETE FROM user_role WHERE user_id IN (:existing_ids);
-- DELETE FROM article_like WHERE user_id IN (:existing_ids);
-- DELETE FROM subscription WHERE user_id IN (:existing_ids);
-- UPDATE friend_link SET user_id = NULL WHERE user_id IN (:existing_ids);
-- UPDATE page_view SET user_id = NULL WHERE user_id IN (:existing_ids);
-- DELETE FROM `user` WHERE id IN (:existing_ids);

-- 2. 批量删除角色，:role_ids 只取查询返回的 ID。保留用户、菜单、权限和其他角色的关联。
-- SELECT id FROM `role` WHERE id IN (:ids);
-- DELETE FROM user_role WHERE role_id IN (:role_ids);
-- DELETE FROM role_menu WHERE role_id IN (:role_ids);
-- DELETE FROM role_permission WHERE role_id IN (:role_ids);
-- DELETE FROM `role` WHERE id IN (:role_ids);

-- 3. 新增或编辑权限时检查所属菜单存在且启用。菜单停用不撤销已有动作权限。
-- SELECT id, is_disable FROM menu WHERE id = :menu_id;
-- 批量删除权限时，:permission_ids 仅包含已存在的权限 ID，查询结果为空时结束。
-- SELECT id FROM permission WHERE id IN (:ids);
-- DELETE FROM role_permission WHERE permission_id IN (:permission_ids);
-- DELETE FROM permission WHERE id IN (:permission_ids);

-- 4. 删除菜单前先移走子菜单和所属权限。任一查询仍有子项则停止删除。
-- SELECT id FROM menu WHERE id = :id;
-- SELECT id FROM menu WHERE parent_id = :id LIMIT 1;
-- SELECT id FROM permission WHERE menu_id = :id LIMIT 1;
-- DELETE FROM role_menu WHERE menu_id = :id;
-- DELETE FROM menu WHERE id = :id;

-- 角色授权示例（菜单和权限分两次提交，每次只修改指定角色的授权）
-- SELECT id FROM `role` WHERE id = :role_id;
-- 1. 校验去重后的完整菜单列表及父目录，空数组跳过菜单校验并撤销全部菜单授权。
-- SELECT id, parent_id FROM menu WHERE id IN (:menu_ids);
-- SELECT menu_id FROM role_menu WHERE role_id = :role_id ORDER BY menu_id;
-- 仅批量写入新增项、删除撤销项。对应差集为空时跳过该操作。
-- INSERT INTO role_menu (role_id, menu_id) VALUES (:role_id, :menu_id);
-- DELETE FROM role_menu WHERE role_id = :role_id AND menu_id IN (:removed_ids);
-- 2. 对比原有权限和提交列表，分别校验授予和撤销权限。只执行有变化的部分。
-- SELECT permission_id FROM role_permission WHERE role_id = :role_id ORDER BY permission_id;
-- SELECT id FROM permission WHERE id IN (:added_ids);
-- INSERT INTO role_permission (role_id, permission_id) VALUES (:role_id, :permission_id);
-- DELETE FROM role_permission WHERE role_id = :role_id AND permission_id IN (:removed_ids);

-- 后台分类和标签管理示例
-- 1. 列表和详情统计所有关联文章，包括草稿和回收站中的文章。列表按 order_num、id 升序。
-- SELECT COUNT(*) FROM article WHERE category_id = :category_id;
-- SELECT COUNT(*) FROM article_tag JOIN article ON article.id = article_tag.article_id WHERE tag_id = :tag_id;
-- 2. 排序和显隐分别提交。以下以分类为例，显隐更新行数须与去重后的 ID 数量相同，否则整批回滚。
-- UPDATE category SET order_num = :order_num, update_time = :now WHERE id = :id;
-- UPDATE category SET is_visible = :is_visible, update_time = :now WHERE id IN (:ids);
-- 3. 在同一事务内解除全部文章关联并删除分类，原分类下的文章变为未分类。
-- UPDATE article SET category_id = NULL WHERE category_id IN (:ids);
-- DELETE FROM category WHERE id IN (:ids);

-- 4. 在同一事务内解除关联并删除标签，保留文章和其他标签。
-- DELETE FROM article_tag WHERE tag_id IN (:ids);
-- DELETE FROM tag WHERE id IN (:ids);

-- 文章操作示例
-- 操作权限由后端检查，作者写入还须匹配 author_id，不从表单获取操作者或审核状态。
-- 已启用角色的有效权限合并去重。后台入口要求 admin:access，再按动作校验权限和本人范围。
-- 选项仅查可见分类和标签。编辑回显按原关联查询名称和 is_visible，包含隐藏项。
-- 保存前核对分类及去重后的标签 ID。缺失返回 404，新增隐藏关联返回 409，原隐藏项可以保留或移除。
-- 未回收文章可保存为草稿。本人从草稿、已发布、已驳回或已下架送审，待审稿要修改时先保存草稿。

-- 后台普通稿件列表。仅本人权限时固定作者 ID，回收站将 IS NULL 换为 IS NOT NULL。
-- 标签条件按需添加。分页后按本页文章 ID 批量读取全部标签，包含隐藏项，按关联 ID 升序回显。
-- SELECT article.id, article.title, article.author_id, `user`.nickname AS author_name, article.update_time
-- FROM article JOIN `user` ON `user`.id = article.author_id
-- WHERE article.author_id = :user_id AND article.trash_time IS NULL
--   AND EXISTS (SELECT 1 FROM article_tag WHERE article_id = article.id AND tag_id = :tag_id)
-- ORDER BY article.update_time DESC, article.id DESC LIMIT :page_size OFFSET :offset;
-- SELECT article_id, tag_id FROM article_tag WHERE article_id IN (:article_ids) ORDER BY id;

-- 1. 博客列表、归档、导航、上下篇、推荐和互动共用阅读条件。匿名时 :user_id 为 NULL。
-- 仅博客登录用户同时拥有 admin:access 和 blog:article:details 时 :can_read_private_article 为 1。
-- 标题特殊字符按原文转义。未指定关键字、分类或标签时省略相应条件。
-- SELECT article.id, article.title, article.slug, article.author_id, `user`.nickname AS author_name,
--        `user`.avatar AS author_avatar, category.id AS category_id, category.category_name,
--        category.slug AS category_slug, article.summary, article.cover, article.visibility,
--        article.is_top, article.visit_count, article.publish_time
-- FROM article JOIN `user` ON `user`.id = article.author_id
-- LEFT JOIN category ON category.id = article.category_id AND category.is_visible = 1
-- WHERE article.status = 2 AND article.trash_time IS NULL
--   AND (article.visibility = 0 OR (article.visibility = 1 AND :user_id IS NOT NULL)
--        OR (article.visibility = 2 AND (article.author_id = :user_id OR :can_read_private_article = 1)))
--   AND article.title LIKE :keyword AND category.slug = :category_slug
--   AND EXISTS (SELECT 1 FROM article_tag JOIN tag ON tag.id = article_tag.tag_id
--               WHERE article_tag.article_id = article.id AND tag.is_visible = 1 AND tag.slug = :tag_slug)
-- ORDER BY article.is_top DESC, article.publish_time DESC, article.id DESC LIMIT :page_size OFFSET :offset;
-- 归档按月份起止秒筛选 publish_time，忽略置顶。上下篇比较 (publish_time, id)，较早为上一篇。
-- 导航保留可见分类和标签，按可读文章统计。推荐只使用共享的可见分类或标签，排除本文、去重。

-- 2. 阅读详情才关联正文。匿名时 :user_id 为 NULL，:can_read_private_article 要求 admin:access 和 blog:article:details。
-- SELECT article.id, article.title, article.author_id, article.category_id,
--        article.summary, article.cover, article.article_type,
--        article.original_author, article.source_url, article.publish_time, article_content.content_html,
--        IF(site_setting.comment_enabled = 1 AND article.allow_comment = 1, 1, 0) AS allow_comment
-- FROM article JOIN article_content ON article_content.article_id = article.id
-- LEFT JOIN site_setting ON site_setting.id = 1
-- WHERE article.slug = :slug AND article.status = 2 AND article.trash_time IS NULL
--   AND (article.visibility = 0 OR (article.visibility = 1 AND :user_id IS NOT NULL)
--        OR (article.visibility = 2 AND (article.author_id = :user_id OR :can_read_private_article = 1)));

-- 3. 新建文章。后端按送审权限和 submit 设置 :status，草稿为 0，待审核为 1。
-- START TRANSACTION;
-- INSERT INTO article (author_id, category_id, title, slug, summary, cover, article_type,
--                      original_author, source_url, visibility, allow_comment, status, update_time)
-- VALUES (:user_id, :category_id, :title, :slug, :summary, :cover, :article_type,
--         :original_author, :source_url, :visibility, :allow_comment, :status, :now);
-- SET @article_id = LAST_INSERT_ID();
-- 由后端把 :content_md 渲染并过滤为 :content_html。
-- INSERT INTO article_content (article_id, content_md, content_html)
-- VALUES (@article_id, :content_md, :content_html);
-- 对去重后的标签 ID 批量执行下一句，无标签时跳过。
-- INSERT INTO article_tag (article_id, tag_id) VALUES (@article_id, :tag_id);
-- COMMIT;

-- 4. 作者修改本人文章并送审。下列步骤在一个事务内执行，任何一步失败均回滚。
-- 保存草稿时设 status = 0，保留驳回原因，省略原状态限制。全站编辑可额外指定 is_top。
-- 先校验本人归属、回收和待审状态，不能重复送审。检查不通过时不更新正文或标签。
-- START TRANSACTION;
-- SELECT id, category_id FROM article
-- WHERE id = :id AND author_id = :user_id AND trash_time IS NULL AND status IN (0, 2, 3, 4);
-- UPDATE article
-- SET title = :title, slug = :slug, summary = :summary, cover = :cover, category_id = :category_id,
--     article_type = :article_type, original_author = :original_author, source_url = :source_url,
--     visibility = :visibility, allow_comment = :allow_comment, status = 1,
--     reject_reason = NULL, update_time = :now
-- WHERE id = :id AND author_id = :user_id AND trash_time IS NULL AND status IN (0, 2, 3, 4);
-- 送审更新须影响 1 行，否则回滚并终止，不修改正文和标签。
-- UPDATE article_content SET content_md = :content_md, content_html = :content_html WHERE article_id = :id;
-- DELETE FROM article_tag WHERE article_id = :id;
-- 同新增草稿，按需批量插入选中的标签。
-- INSERT INTO article_tag (article_id, tag_id) VALUES (:id, :tag_id);
-- COMMIT;

-- 5. 管理员审核，按结果执行其中一条。通过时保留首次发布时间。
-- UPDATE article SET status = 2, reject_reason = NULL, publish_time = COALESCE(publish_time, :now)
-- WHERE id = :id AND status = 1 AND trash_time IS NULL;
-- UPDATE article SET status = 3, reject_reason = :reason
-- WHERE id = :id AND status = 1 AND trash_time IS NULL;
-- 直接发布和下架分别校验 blog:article:publish 和 blog:article:offline。状态不允许时返回 409。
-- UPDATE article SET status = 2, reject_reason = NULL, publish_time = COALESCE(publish_time, :now)
-- WHERE id = :id AND status IN (0, 4) AND trash_time IS NULL;
-- UPDATE article SET status = 4 WHERE id = :id AND status = 2 AND trash_time IS NULL;

-- 审核通过或直接发布须先更新 1 行。同一事务内用相同的 :now 记录首次公开时间。
-- 仅此语句更新了 1 行时才产生新文章通知，事务成功提交后再投递。
-- UPDATE article SET first_public_time = :now
-- WHERE id = :id AND status = 2 AND visibility = 0 AND trash_time IS NULL AND first_public_time IS NULL;

-- 6. 管理员设置全站保留天数，仅影响以后移入的文章。0 表示新回收文章不自动清理。
-- UPDATE site_setting SET article_trash_days = :days WHERE id = 1;

-- 7. 作者将本人文章移入回收站。到期时间 :purge_time 为 :now 加上保留天数，
-- 天数为 0 时传 NULL。先按去重 ID 核对整批归属，重复回收跳过已回收项，全站权限不限定作者。
-- SELECT id, author_id, trash_time FROM article WHERE id IN (:ids);
-- SELECT article_trash_days FROM site_setting WHERE id = 1;
-- UPDATE article SET trash_time = :now, purge_time = :purge_time
-- WHERE id IN (:new_trash_ids) AND author_id = :user_id AND trash_time IS NULL;

-- 8. 恢复为草稿，取消清理，保留正文、标签和首次发布时间。
-- UPDATE article SET status = 0, reject_reason = NULL, trash_time = NULL, purge_time = NULL
-- WHERE id IN (:ids) AND author_id = :user_id AND trash_time IS NOT NULL;

-- 9. 永久删除回收站文章。按删除方式选择对应的查询和主表删除语句，在同一事务内完成。
-- 管理员手动删除时校验所选文章均在回收站，否则回滚。
-- SELECT COUNT(*) FROM article WHERE id IN (:ids) AND trash_time IS NOT NULL;
-- 每天北京时间 03:20 清理回收站，每批最多处理 100 篇已到期且仍在回收站的文章。
-- SELECT id FROM article WHERE trash_time IS NOT NULL AND purge_time IS NOT NULL AND purge_time <= :now
-- ORDER BY purge_time, id LIMIT 100;

-- :purge_ids 为本批查询得到的文章 ID。定时任务逐批提交，查不到到期文章时结束。本批回滚时结束本次任务，次日重新查询。
-- DELETE FROM article_content WHERE article_id IN (:purge_ids);
-- DELETE FROM article_tag WHERE article_id IN (:purge_ids);
-- DELETE FROM article_comment WHERE article_id IN (:purge_ids);
-- DELETE FROM article_like WHERE article_id IN (:purge_ids);
-- UPDATE page_view SET article_id = NULL WHERE article_id IN (:purge_ids);
-- 手动删除只要求文章仍在回收站。
-- DELETE FROM article WHERE id IN (:purge_ids) AND trash_time IS NOT NULL;
-- 定时清理使用本批查询时的 :now 复核到期时间。已恢复或尚未到期的文章不满足删除条件。
-- DELETE FROM article WHERE id IN (:purge_ids) AND trash_time IS NOT NULL AND purge_time <= :now;
-- 两种方式均须核对主表删除行数与 :purge_ids 数量，不一致时整批回滚。保留分类、标签、文件和历史访问记录。

-- 评论操作示例
-- 1. 发表评论或回复前须登录并校验文章阅读权限。若文章关闭评论则终止发言，管理员免审也不能绕过开关。
-- SELECT id, allow_comment FROM article
-- WHERE id = :article_id AND status = 2 AND trash_time IS NULL;
-- 主评论按站点设置决定初始状态。用户 ID 来自会话，前端不能指定审核结果。
-- INSERT INTO article_comment (article_id, user_id, content, status)
-- SELECT article.id, :user_id, :content, IF(site_setting.comment_review = 0, 1, 0)
-- FROM article JOIN site_setting ON site_setting.id = 1
-- WHERE article.id = :article_id AND article.status = 2 AND article.trash_time IS NULL
--   AND article.allow_comment = 1 AND site_setting.comment_enabled = 1;
-- 回复时只接受同一文章下已通过的目标，插入 0 行表示目标不可回复。
-- :admin_reply 仅在后台具有 admin:access 和 blog:comment:reply 并以管理身份回复时为 1。普通用户和作者的回复遵循评论审核开关。
-- INSERT INTO article_comment (article_id, user_id, root_id, reply_id, content, status)
-- SELECT article_comment.article_id, :user_id,
--        COALESCE(article_comment.root_id, article_comment.id), article_comment.id, :content,
--        IF(:admin_reply = 1 OR site_setting.comment_review = 0, 1, 0)
-- FROM article_comment
-- JOIN article ON article.id = article_comment.article_id
-- JOIN site_setting ON site_setting.id = 1
-- WHERE article_comment.id = :reply_id AND article_comment.article_id = :article_id
--   AND article_comment.status = 1
--   AND article.status = 2 AND article.trash_time IS NULL
--   AND article.allow_comment = 1 AND site_setting.comment_enabled = 1;

-- 2. 先按文章详情的可见性规则检查阅读权限。主评论分页，再批量取本页的全部回复。
-- SELECT id, user_id, content, create_time FROM article_comment
-- WHERE article_id = :article_id AND root_id IS NULL AND status = 1
-- ORDER BY create_time DESC, id DESC LIMIT :page_size OFFSET :offset;
-- SELECT reply_comment.id, reply_comment.root_id, reply_comment.reply_id, reply_comment.user_id,
--        reply_comment.content, reply_comment.create_time FROM article_comment AS reply_comment
-- JOIN article_comment AS parent_comment ON parent_comment.id = reply_comment.reply_id
--   AND parent_comment.article_id = reply_comment.article_id AND parent_comment.status = 1
--   AND COALESCE(parent_comment.root_id, parent_comment.id) = reply_comment.root_id
-- WHERE reply_comment.article_id = :article_id AND reply_comment.root_id IN (:root_ids) AND reply_comment.status = 1
-- ORDER BY reply_comment.root_id, reply_comment.create_time, reply_comment.id;

-- 3. 作者单独查询自己在本人文章下的回复进度，不放宽公开列表的审核条件。
-- SELECT article_comment.id, article_comment.article_id, article_comment.reply_id,
--        article_comment.status, article_comment.create_time FROM article_comment
-- JOIN article ON article.id = article_comment.article_id
-- WHERE article.author_id = :user_id AND article_comment.user_id = :user_id
--   AND article_comment.article_id = :article_id
--   AND article_comment.reply_id IS NOT NULL ORDER BY article_comment.create_time DESC, article_comment.id DESC;
-- 仅通过待审记录。评论、主留言和友链按去重后的 ID 批量更新，影响行数不符则整批回滚。
-- 不通过的内容由有删除权限的管理员另行删除。
-- UPDATE article_comment SET status = 1
-- WHERE id IN (:ids) AND status = 0;

-- 4. 管理员按直接回复关系删除目标及全部下级，包含待审核回复，保留其他分支。
-- START TRANSACTION;
-- WITH RECURSIVE branch (id, article_id) AS (
--     SELECT id, article_id FROM article_comment WHERE id IN (:ids)
--     UNION
--     SELECT article_comment.id, article_comment.article_id FROM article_comment
--     JOIN branch ON article_comment.article_id = branch.article_id AND article_comment.reply_id = branch.id
-- )
-- SELECT id FROM branch;
-- 后端将查询结果绑定为 :branch_ids，结果为空则跳过删除。
-- DELETE FROM article_comment WHERE id IN (:branch_ids);
-- COMMIT;

-- 文章点赞操作示例
-- 1. 点赞和取消前由后端确认登录。:user_id 和 :can_read_private_article 均从登录会话及权限获取。
-- 仅允许给当前可读的已发布文章点赞，重复请求保留原点赞时间。
-- SELECT EXISTS (SELECT 1 FROM article WHERE article.id = :article_id
--   AND article.status = 2 AND article.trash_time IS NULL
--   AND (article.visibility IN (0, 1)
--        OR (article.visibility = 2 AND (article.author_id = :user_id OR :can_read_private_article = 1))));
-- 不可读时返回 404。插入时由唯一索引防重，重复键视为已点赞。
-- INSERT INTO article_like (article_id, user_id, create_time) VALUES (:article_id, :user_id, :now);

-- 2. 取消前执行同一阅读检查，只取消本人的点赞，重复取消仍成功。
-- DELETE FROM article_like WHERE article_id = :article_id AND user_id = :user_id;

-- 3. 只传入当前页已获准阅读的文章 ID，批量获取点赞数和本人点赞状态。
-- 未登录时 :user_id 为 NULL。没有返回记录的文章按 0 赞、未点赞展示。
-- SELECT article_id, COUNT(*) AS like_count, COUNT(CASE WHEN user_id = :user_id THEN 1 END) AS liked
-- FROM article_like WHERE article_id IN (:article_ids) GROUP BY article_id;

-- 留言板和审核设置示例
-- :can_read_private_message 要求 admin:access 和 blog:leave-word:details。游客的 :user_id 为 NULL，权限值为 0。
-- 私密留言的详情、列表和回复都按主留言检查身份。后台入口还要校验 admin:access。
-- :can_review、:can_reply、:can_delete 分别对应 blog:leave-word:review、blog:leave-word:reply、blog:leave-word:delete。

-- 1. 两个审核开关见站点设置操作示例。只影响新内容，不改变已有审核结果和文章投稿流程。

-- 2. 登录用户发主留言，不能指定回复对象或审核结果。
-- INSERT INTO guestbook_message (user_id, content, is_private, status)
-- SELECT :user_id, :content, :is_private, IF(guestbook_review = 0, 1, 0)
-- FROM site_setting WHERE id = 1 AND guestbook_enabled = 1 AND :user_id IS NOT NULL AND :is_private IN (0, 1);

-- 3. 前台分页读取已通过的主留言，再批量读取本页回复。回复查询独立校验主留言可见性。
-- SELECT id, user_id, content, is_private, create_time FROM guestbook_message
-- WHERE root_id IS NULL AND status = 1
--   AND (is_private = 0 OR user_id = :user_id OR :can_read_private_message = 1)
-- ORDER BY create_time DESC, id DESC LIMIT :page_size OFFSET :offset;
-- SELECT reply_message.id, reply_message.root_id, reply_message.reply_id,
--        reply_message.user_id, reply_message.content, reply_message.create_time
-- FROM guestbook_message AS reply_message
-- JOIN guestbook_message AS root_message ON root_message.id = reply_message.root_id
-- JOIN guestbook_message AS parent_message ON parent_message.id = reply_message.reply_id
--   AND COALESCE(parent_message.root_id, parent_message.id) = reply_message.root_id AND parent_message.status = 1
-- WHERE root_message.id IN (:root_ids) AND root_message.root_id IS NULL AND root_message.status = 1
--   AND (root_message.is_private = 0 OR root_message.user_id = :user_id OR :can_read_private_message = 1)
--   AND reply_message.status = 1 ORDER BY reply_message.root_id, reply_message.create_time, reply_message.id;

-- 后台列表与计数均按主留言限定范围。按当前记录的状态和正文筛选，关键字转义后做字面包含匹配。
-- SELECT guestbook_message.*, `user`.nickname FROM guestbook_message
-- JOIN `user` ON `user`.id = guestbook_message.user_id
-- JOIN guestbook_message AS root_message ON root_message.id = COALESCE(guestbook_message.root_id, guestbook_message.id)
-- WHERE root_message.root_id IS NULL AND (:is_private IS NULL OR root_message.is_private = :is_private)
--   AND (root_message.is_private = 0 OR root_message.user_id = :user_id OR :can_read_private_message = 1)
--   AND (:status IS NULL OR guestbook_message.status = :status)
--   AND (:keyword IS NULL OR guestbook_message.content LIKE :keyword)
-- ORDER BY guestbook_message.create_time DESC, guestbook_message.id DESC LIMIT :page_size OFFSET :offset;

-- 4. 仅批量通过待审主留言，不改变私密标记。更新数与去重后的 ID 数不符时整批回滚并返回 409。
-- UPDATE guestbook_message SET status = 1
-- WHERE id IN (:ids) AND root_id IS NULL AND status = 0
--   AND :can_review = 1 AND (is_private = 0 OR user_id = :user_id OR :can_read_private_message = 1);

-- 5. 仅管理员可以回复。先检查留言开关和回复权限，目标必须属于该讨论且可见。
-- START TRANSACTION;
-- INSERT INTO guestbook_message (user_id, root_id, reply_id, content, status)
-- SELECT :user_id, root_message.id, target_message.id, :content, 1
-- FROM guestbook_message AS target_message
-- JOIN guestbook_message AS root_message ON root_message.id = COALESCE(target_message.root_id, target_message.id)
-- JOIN site_setting ON site_setting.id = 1 AND site_setting.guestbook_enabled = 1
-- WHERE :can_reply = 1 AND (root_message.is_private = 0 OR root_message.user_id = :user_id
--   OR :can_read_private_message = 1)
--   AND :user_id IS NOT NULL AND target_message.id = :reply_id
--   AND root_message.root_id IS NULL AND root_message.status = 1 AND target_message.status = 1;
-- 留言关闭、缺少回复权限或无权查看私密讨论返回 403。目标未通过或已删除时插入 0 行，回滚并返回 404。
-- 仅插入 1 行并提交成功后，按回复 ID 异步复核收件资格，不通知回复人本人。
-- COMMIT;

-- 6. 删除主留言时删除整段讨论，删除回复时仅删除该分支。
-- START TRANSACTION;
-- WITH RECURSIVE branch (id, root_id) AS (
--     SELECT guestbook_message.id, root_message.id AS root_id FROM guestbook_message
--     JOIN guestbook_message AS root_message ON root_message.id = COALESCE(guestbook_message.root_id, guestbook_message.id)
--     WHERE guestbook_message.id IN (:ids) AND root_message.root_id IS NULL AND :can_delete = 1
--       AND (root_message.is_private = 0 OR root_message.user_id = :user_id OR :can_read_private_message = 1)
--     UNION
--     SELECT guestbook_message.id, guestbook_message.root_id FROM guestbook_message
--     JOIN branch ON branch.root_id = guestbook_message.root_id
--       AND (branch.id = branch.root_id OR branch.id = guestbook_message.reply_id)
-- )
-- SELECT id FROM branch;
-- 跳过不存在的记录。其余选中记录不可见时整批回滚并返回 403，否则绑定查询结果为 :branch_ids，空列表不删除。
-- DELETE FROM guestbook_message WHERE id IN (:branch_ids);
-- COMMIT;

-- 友链分组操作示例
-- 1. 后台列出全部分组。名称去除首尾空白后保存，重名由唯一索引拦截。
-- SELECT id, name, order_num FROM friend_link_group ORDER BY order_num, id;
-- INSERT INTO friend_link_group (name) VALUES (:name);
-- UPDATE friend_link_group SET name = :name WHERE id = :id;

-- 2. 同一事务内逐项更新提交的顺序，任一分组不存在则整批回滚。
-- START TRANSACTION;
-- UPDATE friend_link_group SET order_num = :order_num WHERE id = :id;
-- COMMIT;

-- 3. 分组 ID 去重，跳过缺失项。保留全部友链及其审核状态、显隐和组内顺序。
-- START TRANSACTION;
-- UPDATE friend_link SET group_id = NULL WHERE group_id IN (:ids);
-- DELETE FROM friend_link_group WHERE id IN (:ids);
-- COMMIT;

-- 友链操作示例
-- 1. 申请按 IP 每 60 秒最多 10 次，Redis 独立计数。申请人取博客会话，Logo 只允许 HTTP(S) 地址。
-- SELECT link_apply_enabled FROM site_setting WHERE id = 1;
-- SELECT id, email, email_verified_time FROM `user` WHERE id = :user_id AND status = 1;
-- 仅在开放申请、账号启用且当前邮箱非空并已验证时写入。默认显示、排序为 0、未分组。
-- INSERT INTO friend_link (user_id, name, url, description, logo, status)
-- VALUES (:user_id, :name, :url, :description, :logo, 0);

-- 2. 后台列表按名称或网址原文搜索，按需组合审核、分组和显隐条件。联系邮箱只在详情查询。
-- SELECT id, name, url, description, logo, group_id, order_num, is_visible, status, create_time, update_time
-- FROM friend_link WHERE (name LIKE :pattern OR url LIKE :pattern)
--   AND status = :status AND group_id = :group_id AND is_visible = :is_visible
-- ORDER BY order_num, id LIMIT :offset, :page_size;
-- SELECT friend_link.*, `user`.email AS contact_email
-- FROM friend_link LEFT JOIN `user` ON `user`.id = friend_link.user_id
--   AND `user`.email_verified_time IS NOT NULL AND TRIM(`user`.email) <> ''
-- WHERE friend_link.id = :id;

-- 3. 新增、编辑和审核时检查指定的分组。后台新选对象键须登记为 LINK_LOGO，预览地址不入库。
-- SELECT id FROM friend_link_group WHERE id = :group_id;
-- SELECT object_key, purpose FROM `file` WHERE object_key = :logo;
-- INSERT INTO friend_link (name, url, description, logo, group_id, status)
-- VALUES (:name, :url, :description, :logo, :group_id, 1);
-- UPDATE friend_link SET name = :name, url = :url, description = :description, logo = :logo, group_id = :group_id
-- WHERE id = :id;

-- 4. 审核只通过待审申请，分组可清空。影响行数必须等于去重后的申请数，否则整批回滚。
-- START TRANSACTION;
-- UPDATE friend_link SET status = 1, group_id = :group_id WHERE id IN (:ids) AND status = 0;
-- COMMIT;
-- 排序和显隐分别提交，目标缺失时各自整批回滚。删除跳过缺失项，保留分组、文件和限流计数。
-- UPDATE friend_link SET order_num = :order_num, update_time = :now WHERE id = :id;
-- UPDATE friend_link SET is_visible = :is_visible, update_time = :now WHERE id IN (:ids);
-- DELETE FROM friend_link WHERE id IN (:ids);

-- 5. 仅展示可见且审核通过的友链，未分组排在最后。
-- SELECT friend_link_group.id AS group_id, COALESCE(friend_link_group.name, '未分组') AS group_name,
--        friend_link.id, friend_link.name, friend_link.url, friend_link.description, friend_link.logo
-- FROM friend_link LEFT JOIN friend_link_group ON friend_link_group.id = friend_link.group_id
-- WHERE friend_link.status = 1 AND friend_link.is_visible = 1
-- ORDER BY friend_link_group.id IS NULL, friend_link_group.order_num, friend_link_group.id,
--          friend_link.order_num, friend_link.id;

-- 站点设置操作示例
-- 发信时读取当前站名和页脚版权，换站名后下一封邮件使用新名称。
-- SELECT site_name, footer_copyright FROM site_setting WHERE id = 1;

-- 1. Blog 和 Home 共用公开资料。图片对象键由后端转换成展示地址。
-- SELECT site_setting.site_name, site_setting.description, site_setting.logo,
--        site_setting.favicon, site_setting.record_info, site_setting.start_time,
--        site_setting.header_notification, site_setting.sidebar_announcement, site_setting.footer_copyright,
--        site_setting.comment_enabled, site_setting.guestbook_enabled, site_setting.link_apply_enabled,
--        owner_profile.nickname, owner_profile.avatar, owner_profile.intro, owner_profile.card_background
-- FROM site_setting
-- LEFT JOIN owner_profile ON owner_profile.site_id = site_setting.id
-- WHERE site_setting.id = 1;

-- 2. 后台详情另含审核开关、回收站和日志保留天数。两端只对仍有登记的图片签名。
-- SELECT comment_review, guestbook_review, article_trash_days, login_log_retention_days, operation_log_retention_days
-- FROM site_setting WHERE id = 1;
-- SELECT object_key FROM `file` WHERE object_key IN (:logo, :favicon, :avatar, :card_background);

-- 3. 保存时批量核对新选对象键与上传用途。原键可保留，传 NULL 清除。
-- SELECT object_key, purpose FROM `file` WHERE object_key IN (:logo, :favicon);
-- SELECT object_key, purpose FROM `file` WHERE object_key IN (:avatar, :card_background);
-- 网站资料、站长资料、开放开关和审核开关分开保存，保留天数不变。
-- UPDATE site_setting
-- SET site_name = :site_name, description = :description, logo = :logo, favicon = :favicon,
--     record_info = :record_info, start_time = :start_time, header_notification = :header_notification,
--     sidebar_announcement = :sidebar_announcement, footer_copyright = :footer_copyright
-- WHERE id = 1;
-- UPDATE owner_profile
-- SET nickname = :nickname, avatar = :avatar, intro = :intro, card_background = :card_background
-- WHERE site_id = 1;
-- UPDATE site_setting
-- SET comment_enabled = :comment_enabled, guestbook_enabled = :guestbook_enabled,
--     link_apply_enabled = :link_apply_enabled
-- WHERE id = 1 AND :comment_enabled IN (0, 1) AND :guestbook_enabled IN (0, 1)
--   AND :link_apply_enabled IN (0, 1);
-- UPDATE site_setting SET comment_review = :comment_review, guestbook_review = :guestbook_review
-- WHERE id = 1 AND :comment_review IN (0, 1) AND :guestbook_review IN (0, 1);

-- 社交链接操作示例
-- 1. 三端只查可见项。自定义图标和二维码按登记记录批量签名，文件已删除时地址为空。
-- SELECT id, name, icon_type, icon, action_type, action_value FROM social_link
-- WHERE is_visible = 1 ORDER BY order_num, id;

-- 2. 后台分页，按需加入筛选条件。名称关键字已转义 LIKE 特殊字符。
-- SELECT * FROM social_link
-- WHERE name LIKE CONCAT('%', :keyword, '%') AND action_type = :action_type AND is_visible = :is_visible
-- ORDER BY order_num, id LIMIT :offset, :page_size;
-- SELECT * FROM social_link WHERE id = :id;

-- 3. 网址仅允许 HTTP/HTTPS，邮箱保存纯地址。内置图标从前端支持的名称中选取。
-- 新选图标和二维码分别核对 SOCIAL_ICON 和 SOCIAL_QR。编辑不改变原排序和显隐状态。
-- INSERT INTO social_link (name, icon_type, icon, action_type, action_value, order_num, is_visible)
-- VALUES (:name, :icon_type, :icon, :action_type, :action_value, 0, 1);
-- UPDATE social_link SET name = :name, icon_type = :icon_type, icon = :icon,
--     action_type = :action_type, action_value = :action_value WHERE id = :id;

-- 4. 排序逐项更新，显隐按去重后的 ID 集合更新。任一目标缺失时回滚整批操作。
-- UPDATE social_link SET order_num = :order_num WHERE id = :id;
-- UPDATE social_link SET is_visible = :is_visible WHERE id IN (:ids);
-- 删除跳过不存在的链接，保留文件记录。
-- DELETE FROM social_link WHERE id IN (:ids);

-- CV 经历操作示例
-- 1. 公开页面只展示可见经历，按类型分组。日期显示为 2025.09.01，结束日期为空显示“至今”。
-- SELECT experience_type.id AS type_id, experience_type.name AS type_name,
--        experience.id, experience.title, experience.subtitle, experience.logo,
--        experience.content_html, experience.external_url, experience.start_date, experience.end_date
-- FROM experience_type JOIN experience ON experience.type_id = experience_type.id
-- WHERE experience.is_visible = 1
-- ORDER BY experience_type.order_num, experience_type.id, experience.order_num, experience.id;

-- 2. 管理员维护类型。删除仍有经历的类型前，先将这些经历改到其他类型。
-- SELECT id, name, order_num FROM experience_type ORDER BY order_num, id;
-- INSERT INTO experience_type (name) VALUES (:name);
-- UPDATE experience_type SET name = :name WHERE id = :type_id;
-- UPDATE experience_type SET order_num = :order_num WHERE id = :type_id;
-- 同一事务中先检查全部目标类型，含隐藏经历时整批返回 409。
-- SELECT COUNT(*) FROM experience WHERE type_id IN (:type_ids);
-- DELETE FROM experience_type WHERE id IN (:type_ids);

-- 3. 管理员维护经历。渲染 Markdown 后过滤 HTML，外部链接仅允许 HTTP/HTTPS。
-- 新选 Logo 须登记为 EXPERIENCE_LOGO。新增默认显示，组内顺序为 0。
-- INSERT INTO experience (type_id, title, subtitle, logo, content_md, content_html, external_url, start_date, end_date)
-- VALUES (:type_id, :title, :subtitle, :logo, :content_md, :content_html, :external_url, :start_date, :end_date);
-- UPDATE experience SET type_id = :type_id, title = :title, subtitle = :subtitle, logo = :logo,
--     content_md = :content_md, content_html = :content_html, external_url = :external_url,
--     start_date = :start_date, end_date = :end_date
-- WHERE id = :id;
-- UPDATE experience SET order_num = :order_num WHERE id = :id;
-- UPDATE experience SET is_visible = :is_visible WHERE id = :id AND :is_visible IN (0, 1);
-- DELETE FROM experience WHERE id = :id;

-- CV 技能操作示例
-- 1. 只展示可见技能。无可见技能的分组不展示，同一排序值按 ID 稳定排列。
-- SELECT skill_group.id AS group_id, skill_group.name AS group_name, skill.id, skill.name, skill.description,
--        skill.proficiency, skill.icon_type, skill.icon
-- FROM skill_group JOIN skill ON skill.group_id = skill_group.id
-- WHERE skill.is_visible = 1 ORDER BY skill_group.order_num, skill_group.id, skill.order_num, skill.id;

-- 2. 管理员维护分组。删除分组前先移走组内技能，包括隐藏的技能。
-- SELECT id, name, order_num FROM skill_group ORDER BY order_num, id;
-- INSERT INTO skill_group (name) VALUES (:name);
-- UPDATE skill_group SET name = :name WHERE id = :group_id;
-- UPDATE skill_group SET order_num = :order_num WHERE id = :group_id;
-- 任一选中分组仍有关联时整批返回 409。
-- SELECT EXISTS (SELECT 1 FROM skill WHERE group_id IN (:group_ids));
-- DELETE FROM skill_group WHERE id IN (:group_ids);

-- 3. 保存前检查分组存在。新选图片按对象键和 SKILL_ICON 用途核对，公开展示时批量签名。
-- 新增默认显示，组内顺序为 0。换组保留原顺序和显隐。
-- INSERT INTO skill (group_id, name, description, proficiency, icon_type, icon)
-- VALUES (:group_id, :name, :description, :proficiency, :icon_type, :icon);
-- UPDATE skill SET group_id = :group_id, name = :name, description = :description,
--     proficiency = :proficiency, icon_type = :icon_type, icon = :icon WHERE id = :id;
-- UPDATE skill SET order_num = :order_num WHERE id = :id;
-- UPDATE skill SET is_visible = :is_visible WHERE id IN (:ids) AND :is_visible IN (0, 1);
-- DELETE FROM skill WHERE id IN (:ids);

-- 邮件订阅操作示例
-- 1. 用户操作的 :user_id 来自登录会话。首次订阅前先绑定并验证邮箱，三个偏好由用户分别选择。
-- 账号换绑时，邮箱和验证时间在同一事务内更新。未经验证的邮箱不得接收订阅邮件。
-- INSERT INTO subscription (user_id, notify_article, notify_comment_reply, notify_guestbook_reply)
-- SELECT `user`.id, :notify_article, :notify_comment_reply, :notify_guestbook_reply
-- FROM `user` WHERE `user`.id = :user_id AND `user`.status = 1
--   AND `user`.email IS NOT NULL AND `user`.email_verified_time IS NOT NULL;

-- 2. 修改本人偏好。退订不删除记录，重复退订不改写原退订时间。
-- UPDATE subscription SET notify_article = :notify_article, notify_comment_reply = :notify_comment_reply,
--     notify_guestbook_reply = :notify_guestbook_reply WHERE user_id = :user_id AND is_subscribed = 1;
-- UPDATE subscription SET is_subscribed = 0, unsubscribe_time = :now
-- WHERE user_id = :user_id AND is_subscribed = 1;

-- 3. 重新订阅时沿用原偏好，保留上次退订时间和管理员暂停状态。
-- UPDATE subscription JOIN `user` ON `user`.id = subscription.user_id
-- SET subscription.is_subscribed = 1, subscription.subscribe_time = :now
-- WHERE subscription.user_id = :user_id AND subscription.is_subscribed = 0 AND `user`.status = 1
--   AND `user`.email IS NOT NULL AND `user`.email_verified_time IS NOT NULL;

-- 4. 按用户名或当前邮箱筛选订阅，:keyword 为转义后两侧补 % 的关键字。未选条件时省略对应谓词。
-- SELECT subscription.user_id, `user`.nickname, `user`.email, `user`.email_verified_time,
--        subscription.notify_article, subscription.notify_comment_reply, subscription.notify_guestbook_reply,
--        subscription.is_subscribed, subscription.is_disabled, subscription.subscribe_time, subscription.unsubscribe_time
-- FROM subscription JOIN `user` ON `user`.id = subscription.user_id
-- WHERE (`user`.username LIKE :keyword OR `user`.email LIKE :keyword)
--   AND subscription.is_subscribed = :is_subscribed AND subscription.is_disabled = :is_disabled
-- ORDER BY subscription.subscribe_time DESC, subscription.user_id DESC LIMIT :offset, :page_size;

-- 管理员暂停或恢复投递，不能代替用户订阅。删除订阅保留账号。
-- UPDATE subscription SET is_disabled = :is_disabled
-- WHERE user_id = :target_user_id AND :is_disabled IN (0, 1);
-- DELETE FROM subscription WHERE user_id = :target_user_id;

-- 发信前按通知类型核对当前收件地址。业务事件还需按下列规则核对可见性和触发条件。
-- SELECT `user`.email FROM subscription JOIN `user` ON `user`.id = subscription.user_id
-- WHERE subscription.user_id = :user_id AND subscription.is_subscribed = 1 AND subscription.is_disabled = 0
--   AND `user`.status = 1 AND `user`.email IS NOT NULL AND `user`.email_verified_time IS NOT NULL
--   AND CASE :notification WHEN 'ARTICLE' THEN subscription.notify_article
--                          WHEN 'COMMENT_REPLY' THEN subscription.notify_comment_reply
--                          WHEN 'GUESTBOOK_REPLY' THEN subscription.notify_guestbook_reply END = 1;

-- 5. 首次公开事务提交后按用户 ID 升序分批读取收件人。每封发送前按相同条件和单个用户 ID 复核邮箱与资格。
-- SELECT subscription.user_id, `user`.email FROM subscription JOIN `user` ON `user`.id = subscription.user_id
-- JOIN article ON article.id = :article_id
-- WHERE subscription.is_subscribed = 1 AND subscription.is_disabled = 0 AND subscription.notify_article = 1
--   AND `user`.status = 1 AND `user`.email IS NOT NULL AND `user`.email_verified_time IS NOT NULL
--   AND article.status = 2 AND article.visibility = 0 AND article.trash_time IS NULL
--   AND article.first_public_time IS NOT NULL
--   AND subscription.subscribe_time <= article.first_public_time AND subscription.user_id > :last_user_id
-- ORDER BY subscription.user_id LIMIT 100;

-- 6. 回复首次通过审核或免审写入的事务提交后，仅通知被直接回复的人，排除自己回复自己。
-- 文章评论回复发送前还须确认收件人仍有文章阅读权限。:id 为新回复 ID。
-- SELECT `user`.email FROM article_comment AS reply_comment
-- JOIN article_comment AS parent_comment ON parent_comment.id = reply_comment.reply_id
--   AND parent_comment.article_id = reply_comment.article_id
--   AND COALESCE(parent_comment.root_id, parent_comment.id) = reply_comment.root_id
-- JOIN article_comment AS root_comment ON root_comment.id = reply_comment.root_id
--   AND root_comment.article_id = reply_comment.article_id AND root_comment.root_id IS NULL AND root_comment.status = 1
-- JOIN article ON article.id = reply_comment.article_id
-- JOIN subscription ON subscription.user_id = parent_comment.user_id
-- JOIN `user` ON `user`.id = subscription.user_id
-- WHERE reply_comment.id = :id AND reply_comment.status = 1 AND reply_comment.user_id <> parent_comment.user_id
--   AND parent_comment.status = 1 AND article.status = 2 AND article.trash_time IS NULL
--   AND (article.visibility IN (0, 1) OR (article.visibility = 2 AND (article.author_id = `user`.id OR EXISTS (
--       SELECT 1 FROM user_role JOIN `role` ON `role`.id = user_role.role_id AND `role`.status = 1
--       JOIN role_permission ON role_permission.role_id = `role`.id
--       JOIN permission ON permission.id = role_permission.permission_id
--       WHERE user_role.user_id = `user`.id AND permission.status = 1
--          AND permission.permission_key IN ('admin:access', 'blog:article:details')
--       GROUP BY user_role.user_id HAVING COUNT(DISTINCT permission.permission_key) = 2
--   ))))
--   AND subscription.is_subscribed = 1 AND subscription.is_disabled = 0 AND subscription.notify_comment_reply = 1
--   AND `user`.status = 1 AND `user`.email IS NOT NULL AND `user`.email_verified_time IS NOT NULL;

-- 7. 私密留言仅通知有权查看该讨论的被回复人，邮件不附私密正文。
-- SELECT `user`.email FROM guestbook_message AS reply_message
-- JOIN guestbook_message AS parent_message ON parent_message.id = reply_message.reply_id
--   AND COALESCE(parent_message.root_id, parent_message.id) = reply_message.root_id
-- JOIN guestbook_message AS root_message ON root_message.id = reply_message.root_id
-- JOIN subscription ON subscription.user_id = parent_message.user_id
-- JOIN `user` ON `user`.id = subscription.user_id
-- WHERE reply_message.id = :id AND reply_message.status = 1 AND reply_message.user_id <> parent_message.user_id
--   AND parent_message.status = 1 AND root_message.root_id IS NULL AND root_message.status = 1
--   AND (root_message.is_private = 0 OR root_message.user_id = parent_message.user_id OR EXISTS (
--       SELECT 1 FROM user_role JOIN `role` ON `role`.id = user_role.role_id AND `role`.status = 1
--       JOIN role_permission ON role_permission.role_id = `role`.id
--       JOIN permission ON permission.id = role_permission.permission_id
--       WHERE user_role.user_id = `user`.id AND permission.status = 1
--          AND permission.permission_key IN ('admin:access', 'blog:leave-word:details')
--       GROUP BY user_role.user_id HAVING COUNT(DISTINCT permission.permission_key) = 2
--   ))
--   AND subscription.is_subscribed = 1 AND subscription.is_disabled = 0 AND subscription.notify_guestbook_reply = 1
--   AND `user`.status = 1 AND `user`.email IS NOT NULL AND `user`.email_verified_time IS NOT NULL;

-- 访问统计操作示例
-- 1. 普通页面上报和访客连接均核对 Origin 与站点基址，并检查 IP 封禁。在线状态保存在单实例内存，登记和心跳不写访问数据。
-- 文章详情 GET 携带 Origin 时校验博客来源。站点固定 BLOG，路径为 /articles/{slug}，只记录来源主机名。
-- 每次成功打开页面只上报一次，文章详情由详情入口记录，前端不再重复上报。刷新或再次打开另计一次。
-- 在同一连接和事务内执行。:user_id 取自当前会话，未登录传 NULL，非文章页面的 :article_id 传 NULL。
-- START TRANSACTION;
-- 仅文章详情执行以下更新，再查询包含本次计数的详情。更新未命中或详情缺失时返回 404 并回滚。
-- UPDATE article SET visit_count = visit_count + 1
-- WHERE slug = :slug AND status = 2 AND trash_time IS NULL
--   AND (visibility = 0 OR (visibility = 1 AND :user_id IS NOT NULL)
--        OR (visibility = 2 AND (author_id = :user_id OR :can_read_private_article = 1)));
-- INSERT INTO visitor (visitor_key, last_ip, first_visit_time, last_visit_time)
-- VALUES (:visitor_key, :ip, :now, :now)
-- ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id),
--     last_ip = IF(:now >= last_visit_time, :ip, last_ip), last_visit_time = GREATEST(last_visit_time, :now);
-- SET @visitor_id = LAST_INSERT_ID();
-- INSERT INTO page_view (site, visitor_id, user_id, article_id, page_path, referrer_host,
--                        country, province, city, browser, device_type, view_time)
-- VALUES (:site, @visitor_id, :user_id, :article_id, :page_path, :referrer_host,
--         :country, :province, :city, :browser, :device_type, :now);
-- 访客或访问明细保存失败时回滚本次阅读量。
-- COMMIT;

-- 后台访客列表只返回 ID 和访问时间，按需添加 ID、UUID 精确筛选条件。详情另需查看详情权限。
-- SELECT id, first_visit_time, last_visit_time FROM visitor
-- WHERE id = :visitor_id AND visitor_key = :visitor_key
-- ORDER BY last_visit_time DESC, id DESC LIMIT :offset, :page_size;
-- SELECT id, first_visit_time, last_visit_time, visitor_key, last_ip FROM visitor WHERE id = :visitor_id;

-- 2. 单站区间总量。时间含起始、不含结束，跨天访问的同一访客只计一次。
-- SELECT COUNT(*) AS pv, COUNT(DISTINCT visitor_id) AS uv FROM page_view
-- WHERE site = :site AND view_time >= :start_time AND view_time < :end_time;

-- 3. 每日趋势、地区和来源各自在组内去重。直接访问保留在空域名组。
-- SELECT DATE(view_time) AS `date`, COUNT(*) AS pv, COUNT(DISTINCT visitor_id) AS uv
-- FROM page_view WHERE site = :site AND view_time >= :start_time AND view_time < :end_time
-- GROUP BY DATE(view_time) ORDER BY DATE(view_time);
-- SELECT country, province, city, COUNT(*) AS pv, COUNT(DISTINCT visitor_id) AS uv
-- FROM page_view WHERE site = :site AND view_time >= :start_time AND view_time < :end_time
-- GROUP BY country, province, city ORDER BY pv DESC, country, province, city;
-- SELECT referrer_host, COUNT(*) AS pv, COUNT(DISTINCT visitor_id) AS uv
-- FROM page_view WHERE site = :site AND view_time >= :start_time AND view_time < :end_time
-- GROUP BY referrer_host ORDER BY pv DESC, referrer_host;

-- 4. 仅 BLOG 查询仍存在的文章，按区间内实际打开次数排行。私密文章仅作者或有全站详情权限的后台账号可见。
-- SELECT article.id AS article_id, article.title, COUNT(*) AS views
-- FROM page_view JOIN article ON article.id = page_view.article_id
-- WHERE page_view.site = 'BLOG' AND page_view.view_time >= :start_time AND page_view.view_time < :end_time
--   AND (article.visibility <> 2 OR article.author_id = :user_id OR :can_read_private_article = 1)
-- GROUP BY article.id, article.title ORDER BY views DESC, article.id;

-- 5. 明细保留访问时的身份、地区和设备。按文章筛选时只匹配可见关联。
-- SELECT page_view.id, page_view.site, page_view.visitor_id, page_view.user_id, article.id AS article_id,
--        CASE WHEN page_view.article_id IS NULL OR article.id IS NOT NULL THEN page_view.page_path END AS page_path,
--        page_view.referrer_host, page_view.country, page_view.province, page_view.city,
--        page_view.browser, page_view.device_type, page_view.view_time
-- FROM page_view LEFT JOIN article ON article.id = page_view.article_id
--   AND (article.visibility <> 2 OR article.author_id = :user_id OR :can_read_private_article = 1)
-- WHERE page_view.site = :site AND page_view.view_time >= :start_time AND page_view.view_time < :end_time
--   AND (:visitor_id IS NULL OR page_view.visitor_id = :visitor_id)
--   AND (:article_id IS NULL OR article.id = :article_id)
-- ORDER BY page_view.view_time DESC, page_view.id DESC LIMIT :offset, :page_size;

-- 6. 按站点分批清理指定时间前的访问明细。清理会影响历史统计，不扣减文章累计阅读量。
-- DELETE FROM page_view WHERE site = :site AND view_time < :cutoff LIMIT 500;
-- 一次请求循环执行到删除不足 500 行。后台操作日志记为“清理”，对象为“页面访问记录”，目标 ID 为空。

-- 7. 首页待审数。按文章、评论、留言和友链审核权限分别执行，无权项不查询、不返回。
-- SELECT COUNT(*) AS articles FROM article WHERE status = 1 AND trash_time IS NULL;
-- SELECT COUNT(*) AS comments FROM article_comment WHERE status = 0;
-- SELECT COUNT(*) AS messages FROM guestbook_message WHERE status = 0 AND root_id IS NULL
--   AND (is_private = 0 OR user_id = :user_id OR :can_read_private_message = 1);
-- SELECT COUNT(*) AS links FROM friend_link WHERE status = 0;

-- IP 封禁操作示例
-- 1. 在 Blog、Home、CV 请求入口检查，命中时拒绝请求且不计入访问统计。
-- 客户端 IP 取自连接或可信代理。:ip_address 使用网络字节序，IPv4 映射地址按 IPv4 存储。
-- SELECT 1 FROM ip_block WHERE ip_address = :ip_address
--   AND (expire_time IS NULL OR expire_time > :now);

-- 2. 按 IP 查询已有规则，未找到时新增，已有规则则覆盖原因和到期时间。
-- SELECT 1 FROM ip_block WHERE ip_address = :ip_address LIMIT 1;
-- INSERT INTO ip_block (ip_address, reason, expire_time, create_time, update_time)
-- VALUES (:ip_address, :reason, :expire_time, :now, :now);
-- UPDATE ip_block SET reason = :reason, expire_time = :expire_time, update_time = :now
-- WHERE ip_address = :ip_address;

-- 3. 查询生效中的封禁规则。到期自动放行，也可按 IP 提前解封。
-- SELECT INET6_NTOA(ip_address) AS ip, reason, expire_time, create_time, update_time FROM ip_block
-- WHERE expire_time IS NULL OR expire_time > :now
-- ORDER BY update_time DESC, ip_address LIMIT :page_size OFFSET :offset;
-- DELETE FROM ip_block WHERE ip_address = :ip_address;

-- 登录和操作日志示例
-- 1. 认证成功时在同一事务更新最近登录信息和写入日志。认证失败只写日志，保留业务原因原文。
-- UPDATE `user` SET last_login_time = :now, last_login_ip = :ip, last_login_location = :region
-- WHERE id = :user_id AND status = 1 AND password_hash = :verified_password_hash;
-- 登录入口取自服务端。无法识别账号时 user_id 为空，不记录密码、验证码或令牌。
-- INSERT INTO login_log (user_id, login_entry, login_method, success, failure_reason,
--                        ip_address, region, browser, device_type, login_time)
-- VALUES (:user_id, :login_entry, :login_method, :success, :failure_reason,
--         :ip, :region, :browser, :device_type, :now);

-- 2. 后台写操作日志独立提交，操作人 ID 取自后台会话。
-- :target_id 为十进制业务 ID 或规范化的目标 IP，无法确定单个目标时为空。:ip 为操作人 IP。
-- INSERT INTO operation_log (user_id, action, target_type, target_id, success, failure_reason, ip_address)
-- VALUES (:user_id, :action, :target_type, :target_id, :success, :failure_reason, :ip);

-- 3. 后台按时间范围分别分页，按需加入各项等值条件。列表和详情分别鉴权，不依赖用户记录。
-- SELECT id, user_id, login_entry, login_method, success, failure_reason, ip_address,
--        region, browser, device_type, login_time
-- FROM login_log WHERE login_time >= :start_time AND login_time < :end_time
-- AND user_id = :user_id AND success = :success AND login_entry = :login_entry AND login_method = :login_method
-- ORDER BY login_time DESC, id DESC LIMIT :page_size OFFSET :offset;
-- SELECT * FROM login_log WHERE id = :id;
-- SELECT id, user_id, action, target_type, target_id, success, failure_reason, ip_address, operation_time
-- FROM operation_log WHERE operation_time >= :start_time AND operation_time < :end_time
-- AND user_id = :user_id AND success = :success
-- AND action = :action AND target_type = :target_type AND target_id = :target_id
-- ORDER BY operation_time DESC, id DESC LIMIT :page_size OFFSET :offset;
-- SELECT * FROM operation_log WHERE id = :id;

-- 4. 管理员同时保存两项保留天数，调整期限会影响对应的已有日志。
-- UPDATE site_setting SET login_log_retention_days = :login_days, operation_log_retention_days = :operation_days
-- WHERE id = 1 AND :login_days BETWEEN 0 AND 65535 AND :operation_days BETWEEN 0 AND 65535;

-- 两个任务各自读取保留天数，未配置或为 0 时跳过该任务。
-- 各自用执行时间减去保留天数得到 cutoff，循环到单批删除不足 500 条。
-- 5. 每天北京时间 03:00 清理登录日志。
-- SELECT login_log_retention_days FROM site_setting WHERE id = 1;
-- SELECT id FROM login_log WHERE login_time < :cutoff ORDER BY login_time, id LIMIT 500;
-- DELETE FROM login_log WHERE id IN (:login_log_ids);

-- 6. 每天北京时间 03:10 清理操作日志。
-- SELECT operation_log_retention_days FROM site_setting WHERE id = 1;
-- SELECT id FROM operation_log WHERE operation_time < :cutoff ORDER BY operation_time, id LIMIT 500;
-- DELETE FROM operation_log WHERE id IN (:operation_log_ids);

-- 文件管理操作示例
-- 上传请求按 IP 在 Redis 中独立计数。每 60 秒博客本人头像最多 3 次，后台用户头像最多 5 次。
-- 博客更换本人头像前先确认账号有效，未命中时返回 401，不上传图片。
-- SELECT COUNT(*) FROM `user` WHERE id = :user_id AND status = 1;

-- 1. 上传文件使用唯一对象键，外链不登记。事务回滚时清理本次上传的对象。
-- 业务入口按用途选择 UploadEnum，目录用于生成 object_key，枚举名用于登记和筛选。
-- 例如上传站长头像时传 kind=AVATAR，object_key 为 owner/ 加存储文件名，purpose 为 OWNER_AVATAR。
-- 用户头像用途为 USER_AVATAR。后台上传的 business_id 为空，博客上传时与 uploader_id 均为当前用户 ID。
-- 站点图片的 business_id 为 1，uploader_id 为后台登录用户 ID。
-- 网站图片用途为 SITE_LOGO、SITE_FAVICON，站长图片用途为 OWNER_AVATAR、OWNER_BACKGROUND。
-- INSERT INTO `file` (object_key, original_name, stored_name, mime_type, size_bytes, purpose, business_id, uploader_id)
-- VALUES (:object_key, :original_name, :stored_name, :mime_type, :size_bytes, :purpose, :business_id, :user_id);

-- 博客更换本人头像与文件登记在同一事务内执行。上传期间账号失效时更新未命中，回滚并保留原头像。
-- UPDATE `user` SET avatar = :object_key WHERE id = :user_id AND status = 1;

-- 2. 文件列表按上传时间倒序，同一秒按 ID 倒序。未指定的筛选条件可省略。
-- 起止时间可单独指定。省略或空白的时间对应 NULL，查询时忽略该边界。
-- :keyword 中的反斜杠、百分号和下划线按字面值转义。
-- SELECT id, original_name, stored_name, mime_type, size_bytes, purpose, business_id, uploader_id, create_time
-- FROM `file`
-- WHERE (:keyword IS NULL OR original_name LIKE CONCAT('%', :keyword, '%')
--                          OR stored_name LIKE CONCAT('%', :keyword, '%'))
--   AND (:purpose IS NULL OR purpose = :purpose)
--   AND (:start_time IS NULL OR create_time >= :start_time)
--   AND (:end_time IS NULL OR create_time < :end_time)
-- ORDER BY create_time DESC, id DESC LIMIT :page_size OFFSET :offset;

-- 3. 预览和删除分别鉴权，按文件 ID 查对象键。预览时确认 OSS 对象存在，不保存签名链接。
-- SELECT id, object_key FROM `file` WHERE id = :id;
-- 4. 无论是否正在使用都允许删除。OSS 删除成功或对象已不存在后，物理删除该行。
-- OSS 删除失败时保留该行供重试。批量操作按文件分别处理。
-- DELETE FROM `file` WHERE id = :id;
