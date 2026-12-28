package com.xuan.controller.admin;

import org.h2.api.Trigger;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

/**
 * 在目标校验完成后、更新或删除前，用另一个 H2 连接先提交样本删除。
 */
public class ConcurrentDeleteTrigger implements Trigger {

    private String deleteSql;
    private boolean deleted;

    /**
     * 每个用例只在受测主表上创建一次语句级触发器。
     *
     * @param connection 创建触发器的连接
     * @param schemaName 测试表所在的模式
     * @param triggerName 触发器名称
     * @param tableName 本次写入的主表
     * @param before 是否在原语句执行前触发
     * @param type 触发操作类型
     */
    @Override
    public void init(Connection connection, String schemaName, String triggerName, String tableName,
                     boolean before, int type) {
        deleteSql = switch (tableName.toLowerCase(Locale.ROOT)) {
            case "blog_category" -> "DELETE FROM blog_category WHERE category_id = 802";
            case "blog_tag" -> "DELETE FROM blog_tag WHERE tag_id = 802";
            case "sys_menu" -> "DELETE FROM sys_menu WHERE menu_id = 802";
            case "sys_permission" -> "DELETE FROM sys_permission WHERE permission_id = 802";
            case "sys_role" -> "DELETE FROM sys_role WHERE role_id = 802";
            case "sys_user" -> "DELETE FROM sys_user WHERE user_id = 802";
            case "cv_experience" -> "DELETE FROM cv_experience WHERE experience_id = 802";
            case "cv_skill" -> "DELETE FROM cv_skill WHERE skill_id = 802";
            case "home_social_link" -> "DELETE FROM home_social_link WHERE social_id = 802";
            case "blog_friend_link" -> "DELETE FROM blog_friend_link WHERE link_id = 802";
            case "blog_music" -> "DELETE FROM blog_music WHERE music_id = 802";
            case "blog_comment" -> "DELETE FROM blog_comment WHERE comment_id = 2";
            default -> throw new IllegalArgumentException("未配置并发删除样本的表：" + tableName);
        };
    }

    /**
     * 同一批审核可能逐条更新，只有第一条语句需要触发竞争删除。
     *
     * @param connection 原请求的事务连接
     * @param oldRow 语句级触发器没有旧行
     * @param newRow 语句级触发器没有新行
     * @throws SQLException 测试内存库不存在或竞争删除未命中样本
     */
    @Override
    public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
        if (deleted || connection.getAutoCommit()) {
            return;
        }
        commitConcurrentChange(connection, deleteSql);
        deleted = true;
    }

    /**
     * 只在当前 H2 测试库中独立提交一条竞争写入，避免原事务回滚时撤销竞争结果。
     *
     * @param connection 触发写入的事务连接
     * @param concurrentSql 修改指定样本的测试语句
     * @throws SQLException 测试库不存在或受影响的记录不是一条
     */
    static void commitConcurrentChange(Connection connection, String concurrentSql) throws SQLException {
        // 1. 触发器返回的是默认连接地址，按测试库名另开连接并禁止误建新库。
        String databaseName = connection.getCatalog().toLowerCase(Locale.ROOT);
        String databaseUrl = "jdbc:h2:mem:" + databaseName + ";IFEXISTS=TRUE";

        // 2. 确认竞争写入确实命中样本，再继续原请求。
        try (Connection other = DriverManager.getConnection(databaseUrl, "sa", "");
             Statement statement = other.createStatement()) {
            if (statement.executeUpdate(concurrentSql) != 1) {
                throw new SQLException("竞争写入应恰好修改一条记录");
            }
        }
    }
}
