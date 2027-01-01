# DriftingLeaves 容器部署

部署目录可以单独上传。Compose 运行 Java 21 后端和 Nginx，只对外发布 80、443。沿用独立的 MySQL 和 Redis，启动过程不会建库或执行 SQL。

## 准备文件

在项目根目录构建并放入本次的可执行 JAR。以下命令适用于 PowerShell。

```powershell
mvn -f Backend/pom.xml clean verify
Copy-Item Backend/DriftingLeaves-server/target/DriftingLeaves-server-*.jar DockerForDriftingLeaves/backend/DriftingLeaves-server.jar
```

将各前端构建产物放在下表目录，确保每个 `dist` 中有 `index.html`。仓库当前尚无前端构建产物。证书目录内放置 `域名_bundle.pem` 和 `域名.key`，首页证书还需覆盖 `www.driftingleaves.xyz`。

| 站点 | 域名 | 前端目录 | 证书目录 |
| --- | --- | --- | --- |
| 个人首页 | driftingleaves.xyz | html/Home/dist | SSL/SSL-Home |
| 博客 | blog.driftingleaves.xyz | html/Blog/dist | SSL/SSL-Blog |
| 后台 | admin.driftingleaves.xyz | html/Admin/dist | SSL/SSL-Admin |
| 简历 | cv.driftingleaves.xyz | html/CV/dist | SSL/SSL-Cv |

在服务器部署目录首次复制 `.env.example` 为 `.env`，限制文件权限并填写连接参数。更换域名时同步修改 [Nginx 配置](nginx/nginx.conf)、证书和四端地址。四端各自通过同源的 `/api` 请求后端，默认无需跨域白名单。页面访问与访客连接按浏览器 `Origin` 核对 `DL_HOME_URL`、`DL_BLOG_URL`、`DL_CV_URL`，后台订阅核对 `DL_ADMIN_URL`，请填写对应的外部访问基址。

在线人数采用单后端实例内存统计。三个前台通过 `wss://各自域名/api/ws/visitor?site=站点&visitorKey=浏览器UUID` 登记，后台通过 `wss://后台域名/api/admin/ws/statistics` 订阅。Nginx 已配置 HTTP/1.1 升级和 120 秒读取超时。如有上游代理，须保留查询参数、避免在访问日志中记录 UUID，透传 `Origin`、`Upgrade` 和 `Connection`，并允许持续的 WebSocket 连接。客户端每 30 秒发送纯文本 `ping`，服务重启后前台重连、后台重新认证。

- 外部 Docker 网络 `driftingleaves` 须已存在，后端通过它访问 MySQL 和 Redis。示例主机名为 `mysql_8` 和 `redis_7`，不同环境使用独立的 MySQL 数据库。新环境仅在确认目标为空库后手动执行 [初始化脚本](../SQL/drifting_leaves.sql)，脚本不含账号。
- Redis 键统一以 `dl:` 开头。开发和生产共用 Redis 实例时，须将 `DL_REDIS_DATABASE` 设为不同的逻辑库编号。应用默认使用 DB 1，生产示例指定 DB 0。切换键前缀或逻辑库后，用户需要重新登录、重新获取验证码或重新发起未完成的第三方授权。
- 建议使用 MySQL 8.0.16 或更高版本。8.0.13 至 8.0.15 可以执行初始化脚本，但不会执行阅读量、文件字节数等字段的 `CHECK` 约束。
- 图形验证码使用镜像中的 DejaVu 字体，验证码存储需要 Redis 6.2 或更高版本。使用邮箱注册、找回密码或换绑邮箱前，填写 `DL_MAIL_HOST`、`DL_MAIL_PORT`、`DL_MAIL_USERNAME`（发件邮箱）和 `DL_MAIL_PASSWORD`（SMTP 密码或授权码）。SMTP 服务须支持 STARTTLS。图形码和邮箱码有效期分别由 `DL_CAPTCHA_TTL` 和 `DL_EMAIL_CODE_TTL` 设置。HTML 邮件使用后台设置的网站名称和页脚版权，站内链接使用 `DL_BLOG_URL`，留空时省略跳转入口。
- 用户头像、站点图片和文件管理需填写 `.env` 中的 `DL_OSS_*` 配置，使用独立私有桶，允许后端上传、读取和删除对象。签名地址供浏览器直接访问，访问节点需能从浏览器访问。Nginx 请求体上限默认 11 MB，调整 `DL_MAX_REQUEST_SIZE` 时同步修改 `client_max_body_size`。
- Nginx 直接接收客户端请求，覆盖转发头。后端只信任代理地址 `172.29.251.2`。若网段冲突，同时修改 [Compose](docker-compose.yml) 中的子网、固定地址和 `DL_TRUSTED_PROXY_PATTERN`。
- GitHub、Gitee 分别配置 `DL_GITHUB_*`、`DL_GITEE_*` 下的 `CLIENT_ID`、`CLIENT_SECRET` 和 `REDIRECT_URI`。在平台登记的地址须与示例中的博客授权完成页一致，更换域名时同步修改 `DL_BLOG_URL` 和两处回跳地址。博客前端须实现这两个路由，按[回调约定](../docs/api/blog.md#callback)提交票据。Redis 中的授权状态默认保留 5 分钟，可通过 `DL_OAUTH_STATE_TTL` 调整。
- `.env`、证书、JAR 和前端产物仅用于部署，不纳入版本控制。镜像构建只读取指定的后端 JAR。

## 启动和检查

在服务器部署目录执行，首次启动前确认端口可用、四套证书已就位。

```sh
docker compose config --quiet
docker compose up -d --build
docker compose exec nginx nginx -t
docker compose ps
curl -i https://blog.driftingleaves.xyz/api/health
curl -I https://blog.driftingleaves.xyz/index.html
```

健康检查应返回 HTTP 200 和 `{"status":"UP"}`，仅表示代理和应用可响应。检查业务接口还需要有效的 MySQL、Redis 配置。更新 JAR 后重新运行 `docker compose up -d --build backend`。更新证书或 Nginx 配置后执行 `docker compose exec nginx nginx -t`，通过后再执行 `docker compose exec nginx nginx -s reload`。

## 缓存规则

| 响应 | Cache-Control |
| --- | --- |
| 四端 API、入口 HTML、前端路由回退页和错误响应 | `no-store` |
| `/assets/`、`/js/` 下文件名带内容哈希的脚本、样式、图片、字体 | `public, max-age=31536000, immutable` |
| 固定地址的脚本、样式、图片和字体 | `no-cache`，复用前向服务器验证 |
| OSS 用户头像、站点图片和文件预览 | 对象元数据和签名请求指定 `no-store` |

长期缓存要求构建工具在扩展名前加上分隔符 `-` 或 `.` 和 8 至 64 位十六进制内容哈希，例如 `/assets/app-a83f21bc.js`。保留这种命名给内容变化就会更换地址的文件。其他命名按固定地址处理。发版时先上传新资源，再替换入口文件。

浏览器直连 OSS 时，Nginx 的规则不会生效。接入公开图片上传时，仅对每次更换对象键的公开资源设置一年缓存，私有对象禁止缓存。
