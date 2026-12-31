UPDATE menu SET title = '内容管理' WHERE id = 3;
UPDATE menu SET name = 'ContentComment' WHERE id = 32;
INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (11, 1, 'system:menu:list', 1), (12, 1, 'system:menu:search', 1),
    (13, 1, 'system:menu:details', 1), (14, 1, 'system:menu:status:update', 1),
    (15, 1, 'system:menu:delete', 1), (16, 1, 'system:menu:add', 1), (17, 1, 'system:menu:update', 1),
    (21, 1, 'system:permission:list', 1), (22, 1, 'system:permission:search', 1),
    (23, 1, 'system:permission:details', 1), (24, 1, 'system:permission:status:update', 1),
    (25, 1, 'system:permission:delete', 1), (26, 1, 'system:permission:add', 1),
    (27, 1, 'system:permission:update', 1);
INSERT INTO role_permission (role_id, permission_id) SELECT 1, id FROM permission WHERE id > 10;
-- 作者可浏览菜单和搜索权限，不能搜索菜单或浏览权限列表。
INSERT INTO role_permission (role_id, permission_id) VALUES (2, 11), (2, 22);
