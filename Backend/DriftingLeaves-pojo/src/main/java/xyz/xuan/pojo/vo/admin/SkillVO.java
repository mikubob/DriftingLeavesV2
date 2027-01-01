package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台技能列表项和编辑详情
 */
@Data
public class SkillVO {

    // 技能 ID
    private Long id;

    // 所属技能分组 ID
    private Long groupId;

    // 技能名称
    private String name;

    // 技能说明
    private String description;

    // 熟练度百分比，0 到 100
    private Integer proficiency;

    // 图标类型，1 前端内置图标，2 自定义图片
    private Integer iconType;

    // 内置图标名称或自定义图标 OSS 对象键
    private String icon;

    // 自定义图标预览地址，内置图标或文件删除后为空
    private String iconUrl;

    // 组内显示顺序
    private Integer orderNum;

    // 显示状态，1 显示，0 隐藏
    private Integer isVisible;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
