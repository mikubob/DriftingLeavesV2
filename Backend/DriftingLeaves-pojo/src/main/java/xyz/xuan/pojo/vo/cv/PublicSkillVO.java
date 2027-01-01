package xyz.xuan.pojo.vo.cv;

import lombok.Data;

/**
 * 简历公开展示的技能
 */
@Data
public class PublicSkillVO {

    // 技能 ID
    private Long id;

    // 技能名称
    private String name;

    // 技能说明
    private String description;

    // 熟练度百分比，0 到 100
    private Integer proficiency;

    // 图标类型，1 前端内置图标，2 自定义图片
    private Integer iconType;

    // 内置图标名称或图片签名地址，文件删除后为空
    private String icon;
}
