INSERT INTO permission (id, menu_id, permission_key, status) VALUES
    (21, 1, 'system:user:list', 1),
    (23, 1, 'system:user:details', 1),
    (24, 1, 'system:user:status:update', 1),
    (25, 1, 'system:user:delete', 1),
    (26, 1, 'system:user:role:add', 1),
    (27, 1, 'system:user:role:delete', 1);
INSERT INTO role_permission (role_id, permission_id) VALUES
    (1, 12), (1, 21), (1, 23), (1, 24), (1, 25), (1, 26), (1, 27);

CREATE TABLE article (author_id BIGINT, trash_time DATETIME);
CREATE TABLE article_comment (user_id BIGINT);
CREATE TABLE guestbook_message (user_id BIGINT);
CREATE TABLE article_like (user_id BIGINT);
CREATE TABLE subscription (user_id BIGINT PRIMARY KEY);
CREATE TABLE friend_link (id BIGINT PRIMARY KEY, user_id BIGINT);
CREATE TABLE page_view (id BIGINT PRIMARY KEY, user_id BIGINT);

INSERT INTO article_like VALUES (10);
INSERT INTO subscription VALUES (10);
INSERT INTO friend_link VALUES (1, 10);
INSERT INTO page_view VALUES (1, 10);
