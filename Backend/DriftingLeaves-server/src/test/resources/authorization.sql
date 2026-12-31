CREATE TABLE `user` (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, status INT, username VARCHAR_IGNORECASE(64) UNIQUE, nickname VARCHAR(64),
    password_hash VARCHAR(255), email VARCHAR_IGNORECASE(254) UNIQUE, email_verified_time DATETIME,
    avatar VARCHAR(512), intro VARCHAR(500), last_login_time DATETIME, last_login_ip VARCHAR(45),
    last_login_location VARCHAR(192), create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
CREATE TABLE `file` (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, object_key VARCHAR(512) NOT NULL UNIQUE,
    original_name VARCHAR(255) NOT NULL, stored_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(100) NOT NULL, size_bytes BIGINT NOT NULL CHECK (size_bytes >= 0),
    purpose VARCHAR(32) NOT NULL, business_id BIGINT, uploader_id BIGINT NOT NULL, create_time DATETIME NOT NULL
);
CREATE TABLE user_oauth (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, source VARCHAR(32) NOT NULL,
    uuid VARCHAR(255) NOT NULL, create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id, source), UNIQUE (source, uuid)
);
CREATE TABLE ip_block (
    ip_address VARBINARY(16) PRIMARY KEY, reason VARCHAR(255), expire_time DATETIME,
    create_time DATETIME NOT NULL, update_time DATETIME NOT NULL
);
CREATE TABLE operation_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, action VARCHAR(64), target_type VARCHAR(64),
    target_id VARCHAR(128), success INT, failure_reason VARCHAR(255), ip_address VARCHAR(45),
    operation_time DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE login_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, login_entry VARCHAR(32), login_method VARCHAR(32),
    success INT, failure_reason VARCHAR(255), ip_address VARCHAR(45), region VARCHAR(192),
    browser VARCHAR(64), device_type VARCHAR(32), login_time DATETIME
);
CREATE TABLE `role` (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, role_name VARCHAR(64) NOT NULL, role_key VARCHAR(64) NOT NULL UNIQUE,
    status INT NOT NULL, order_num INT NOT NULL, remark VARCHAR(255),
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP, update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
CREATE TABLE permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, menu_id BIGINT, permission_key VARCHAR(100) UNIQUE,
    permission_desc VARCHAR(100), status INT, create_time DATETIME, update_time DATETIME
);
CREATE TABLE user_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, role_id BIGINT NOT NULL, UNIQUE (user_id, role_id)
);
CREATE TABLE role_permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, role_id BIGINT NOT NULL, permission_id BIGINT NOT NULL,
    UNIQUE (role_id, permission_id)
);
CREATE TABLE menu (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, parent_id BIGINT, order_num INT, is_disable INT, hide_in_menu INT,
    title VARCHAR(50), icon VARCHAR(50), path VARCHAR(255), component VARCHAR(255), redirect VARCHAR(255),
    affix INT, name VARCHAR(255), url VARCHAR(255), hide_in_breadcrumb INT, hide_children_in_menu INT,
    keep_alive INT, target VARCHAR(255), create_time DATETIME, update_time DATETIME
);
CREATE TABLE role_menu (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, role_id BIGINT NOT NULL, menu_id BIGINT NOT NULL, UNIQUE (role_id, menu_id)
);

INSERT INTO `user` (id, status, username, nickname, email, email_verified_time) VALUES
    (7, 1, 'admin', '管理员', NULL, NULL),
    (8, 0, 'disabled', '停用', NULL, NULL),
    (9, 1, 'reader', '读者', 'reader@example.com', NULL),
    (10, 1, 'author', '作者', 'author@example.com', CURRENT_TIMESTAMP);
-- 测试账号密码为“ password ”，首尾各含一个空格。
UPDATE `user` SET password_hash = '$2a$04$eaBjXL21Si6XUgOLpNRRTOJ3ieBgi/nwXPR.SDOssVpA2xkHK0VFy';
INSERT INTO user_oauth (user_id, source, uuid) VALUES (10, 'GITHUB', '10010');
INSERT INTO `user` (id, status, username, nickname) VALUES (11, 1, 'no_password', '未设置密码');
INSERT INTO `role` (id, role_name, role_key, status, order_num) VALUES
    (1, '管理员', 'ADMIN', 1, 1), (2, '作者', 'AUTHOR', 1, 2),
    (3, '停用角色', 'DISABLED', 0, 3), (4, '普通用户', 'USER', 1, 3);
INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (1, 1, 'admin:access', 1), (2, 31, 'article:edit', 1), (3, 31, 'article:delete', 0);
INSERT INTO user_role (user_id, role_id) VALUES (7, 1), (7, 2), (7, 3), (8, 1), (9, 4), (9, 3), (10, 2);
INSERT INTO role_permission (role_id, permission_id) VALUES (1, 1), (1, 2), (2, 1), (2, 2), (2, 3), (3, 1);
INSERT INTO menu (id, parent_id, order_num, is_disable, hide_in_menu) VALUES
    (1, NULL, 1, 0, 0), (3, NULL, 3, 0, 0), (31, 3, 1, 0, 0),
    (32, 3, 1, 0, 1), (4, NULL, 4, 1, 0), (41, 4, 1, 0, 0), (5, NULL, 5, 0, 0);
INSERT INTO role_menu (role_id, menu_id) VALUES (2, 1), (2, 3), (2, 32), (2, 31), (2, 4), (2, 41), (1, 1), (1, 5);
