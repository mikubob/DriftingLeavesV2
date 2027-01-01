package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 后台操作日志的动作类型
 */
@Getter
@AllArgsConstructor
public enum OperationType {

    ADD("新增"),
    UPDATE("编辑"),
    DELETE("删除"),
    STATUS("启停"),
    UPLOAD("上传"),
    SET("设置"),
    BLOCK("封禁"),
    UNBLOCK("解封"),
    SET_MENUS("设置菜单"),
    SET_PERMISSIONS("设置权限"),
    SET_ROLES("设置角色"),
    REVIEW("审核"),
    PUBLISH("发布"),
    OFFLINE("下架"),
    ORDER("排序"),
    VISIBILITY("显隐"),
    REPLY("回复"),
    TRASH("移入回收站"),
    RESTORE("恢复"),
    CLEAN("清理"),
    PURGE("永久删除");

    // 操作日志保存和展示的中文名称
    private final String description;
}
