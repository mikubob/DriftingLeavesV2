INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (11, 1, 'traffic:visitor:block:list', 1),
    (12, 1, 'traffic:visitor:block', 1),
    (13, 1, 'traffic:visitor:unblock', 1);
INSERT INTO role_permission (role_id, permission_id) VALUES (1, 11), (1, 12), (1, 13);
