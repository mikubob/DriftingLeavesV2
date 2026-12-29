-- 仅供公开阅读测试使用。时钟固定在数据库本地时间 2026-05-01 00:00:00.000。
CREATE TABLE IF NOT EXISTS sys_user(user_id BIGINT PRIMARY KEY, nickname VARCHAR, avatar VARCHAR, email VARCHAR);
CREATE TABLE IF NOT EXISTS blog_category(category_id BIGINT PRIMARY KEY, category_name VARCHAR, slug VARCHAR,
    description VARCHAR, sort_order INT, status INT);
CREATE TABLE IF NOT EXISTS blog_tag(tag_id BIGINT PRIMARY KEY, tag_name VARCHAR, slug VARCHAR,
    create_time TIMESTAMP, update_time TIMESTAMP);
CREATE TABLE IF NOT EXISTS blog_article(article_id BIGINT PRIMARY KEY, author_id BIGINT, category_id BIGINT,
    title VARCHAR, slug VARCHAR UNIQUE, summary VARCHAR DEFAULT '', cover_url VARCHAR, article_type INT DEFAULT 1,
    original_url VARCHAR, status INT, visibility INT, is_top INT, allow_comment INT DEFAULT 1,
    view_count BIGINT DEFAULT 10, comment_count BIGINT DEFAULT 3, publish_time TIMESTAMP(3), deleted_at TIMESTAMP(3),
    create_time TIMESTAMP(3) DEFAULT '2026-01-01',
    update_time TIMESTAMP(3) DEFAULT '2026-04-11 10:30' ON UPDATE CURRENT_TIMESTAMP(3));
CREATE TABLE IF NOT EXISTS blog_article_content(article_id BIGINT PRIMARY KEY, markdown_content LONGTEXT,
    html_content LONGTEXT, update_time TIMESTAMP(3));
CREATE TABLE IF NOT EXISTS blog_article_tag(article_id BIGINT, tag_id BIGINT, PRIMARY KEY(article_id, tag_id));
CREATE TABLE IF NOT EXISTS blog_article_like(article_id BIGINT, user_id BIGINT, PRIMARY KEY(article_id, user_id));
CREATE TABLE IF NOT EXISTS blog_visitor(visitor_id BIGINT AUTO_INCREMENT PRIMARY KEY, fingerprint VARCHAR UNIQUE,
    ip_address VARCHAR, user_agent VARCHAR, country VARCHAR, province VARCHAR, city VARCHAR,
    first_visit_time TIMESTAMP(3), last_visit_time TIMESTAMP(3), is_blocked INT DEFAULT 0,
    blocked_ip_address VARCHAR, blocked_until TIMESTAMP(3));
CREATE TABLE IF NOT EXISTS blog_page_view(view_id BIGINT AUTO_INCREMENT PRIMARY KEY, visitor_id BIGINT,
    user_id BIGINT, article_id BIGINT, site_code VARCHAR, page_path VARCHAR, page_title VARCHAR,
    referer VARCHAR, ip_address VARCHAR, user_agent VARCHAR, view_time TIMESTAMP(3));

DELETE FROM blog_page_view;
DELETE FROM blog_visitor;
DELETE FROM blog_article_like;
DELETE FROM blog_article_tag;
DELETE FROM blog_article_content;
DELETE FROM blog_article;
DELETE FROM blog_category;
DELETE FROM blog_tag;
DELETE FROM sys_user;

INSERT INTO sys_user VALUES (1,'甲','https://img.test/a','private@test.com'),(2,'乙',NULL,NULL);
INSERT INTO blog_category VALUES (2,'隐藏','hidden',NULL,0,0),(3,'分类','Cat','介绍',1,1),
    (4,'其他','other',NULL,1,1),(5,'空分类','empty',NULL,0,1);
INSERT INTO blog_tag VALUES (7,'常用','Tag',NULL,NULL),(8,'限定','only',NULL,NULL),(9,'空标签','unused',NULL,NULL);

-- 不公开的文章与可见项同分类同标签，特意放在相邻时间附近。
INSERT INTO blog_article(article_id,author_id,category_id,title,slug,status,visibility,is_top,publish_time,deleted_at)
VALUES (1,1,3,'草稿','draft',0,1,1,'2026-04-30',NULL),
       (2,1,3,'下架','offline',2,1,1,'2026-04-30',NULL),
       (3,1,3,'私密','private',1,2,1,'2026-04-30',NULL),
       (4,1,3,'回收','trash',1,1,1,'2026-04-30','2026-04-30'),
       (5,1,3,'未来','future',1,1,1,'2026-05-01 00:00:00.001',NULL),
       (6,1,3,'无时间','undated',1,1,1,NULL,NULL),
       (10,1,2,'隐藏分类','hidden-post',1,1,1,'2026-03-31 23:59:59.999',NULL),
       (11,2,99,'缺失分类','missing-post',1,1,0,'2026-04-01',NULL),
       (12,1,3,'Top','top',1,1,1,'2026-04-02',NULL),
       (13,1,3,'十三','p13',1,1,0,'2026-04-03',NULL),
       (14,1,3,'十四','p14',1,1,0,'2026-04-04',NULL),
       (15,1,3,'十五','p15',1,1,0,'2026-04-05',NULL),
       (16,1,3,'十六','p16',1,1,0,'2026-04-06',NULL),
       (17,1,3,'十七','p17',1,1,0,'2026-04-07',NULL),
       (18,2,3,'十八','p18',1,1,0,'2026-04-09',NULL),
       (19,1,3,'十九','Post',1,1,0,'2026-04-09',NULL),
       (20,1,3,'恰好到时','now',1,1,0,'2026-05-01',NULL),
       (21,2,4,'另一分类','last',1,1,0,'2026-05-01',NULL);
UPDATE blog_article SET summary='Summary 100%_done' WHERE article_id=18;
INSERT INTO blog_article_content(article_id,markdown_content)
    SELECT article_id, '正文' FROM blog_article;
UPDATE blog_article_content SET markdown_content='FindMe' WHERE article_id=19;
INSERT INTO blog_article_tag SELECT article_id,7 FROM blog_article WHERE article_id<>11;
INSERT INTO blog_article_tag VALUES (19,8),(18,8),(19,99);
INSERT INTO blog_article_like VALUES (19,1),(19,2);
