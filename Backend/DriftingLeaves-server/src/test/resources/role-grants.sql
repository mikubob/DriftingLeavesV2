INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (11, 1, 'system:role:list', 1), (12, 1, 'system:role:search', 1),
    (13, 1, 'system:role:details', 1), (14, 1, 'system:role:add', 1),
    (15, 1, 'system:role:update', 1), (16, 1, 'system:role:status:update', 1),
    (17, 1, 'system:role:delete', 1), (18, 1, 'system:role:menu:assign', 1),
    (19, 1, 'system:permission:role:add', 1), (20, 1, 'system:permission:role:delete', 1);
INSERT INTO role_permission (role_id, permission_id) SELECT 1, id FROM permission WHERE id >= 11;
-- 作者只能搜索角色和授予权限，不能撤销权限。
INSERT INTO role_permission (role_id, permission_id) VALUES (2, 12), (2, 19);
-- 单独验证只有撤销权限的账号。
INSERT INTO role_permission (role_id, permission_id) VALUES (4, 1), (4, 20);
