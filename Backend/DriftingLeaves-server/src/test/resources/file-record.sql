INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (11, 1, 'system:user:add', 1),
    (12, 1, 'system:user:update', 1),
    (13, 1, 'system:file:list', 1),
    (14, 1, 'system:file:preview', 1),
    (15, 1, 'system:file:delete', 1);
INSERT INTO role_permission (role_id, permission_id) VALUES (1, 11), (1, 13), (1, 14), (1, 15);

INSERT INTO `file` (id, object_key, original_name, stored_name, mime_type, size_bytes, purpose, business_id, uploader_id, create_time)
VALUES (801, 'avatar/a.png', 'river_1.png', 'a.png', 'image/png', 123, 'USER_AVATAR', 9, 9, '2026-05-18 10:00:00'),
       (802, 'avatar/river.png', 'lake.png', 'river.png', 'image/png', 456, 'USER_AVATAR', NULL, 7, '2026-05-18 10:00:00'),
       (803, 'site/c.png', 'river.png', 'c.png', 'image/png', 5000000000, 'SITE_LOGO', NULL, 7, '2026-05-18 11:00:00');
UPDATE `user` SET avatar = 'avatar/a.png' WHERE id = 9;
