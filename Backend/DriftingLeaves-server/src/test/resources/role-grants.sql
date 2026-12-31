INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (11, 1, 'system:role:list', 1),
    (13, 1, 'system:role:details', 1), (14, 1, 'system:role:add', 1),
    (15, 1, 'system:role:update', 1), (16, 1, 'system:role:status:update', 1),
    (17, 1, 'system:role:delete', 1), (18, 1, 'system:role:menu:assign', 1),
    (19, 1, 'system:permission:role:add', 1), (20, 1, 'system:permission:role:delete', 1);
INSERT INTO role_permission (role_id, permission_id) SELECT 1, id FROM permission WHERE id >= 11;
-- 作者可查询角色列表、授予权限，不能撤销权限。
INSERT INTO role_permission (role_id, permission_id) VALUES (2, 11), (2, 19);
-- 普通用户可访问后台并撤销权限。
INSERT INTO role_permission (role_id, permission_id) VALUES (4, 1), (4, 20);
