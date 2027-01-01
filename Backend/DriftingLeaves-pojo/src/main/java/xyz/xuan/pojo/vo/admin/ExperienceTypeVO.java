package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 后台经历类型列表项
 */
@Data
public class ExperienceTypeVO {

    // 类型 ID
    private Long id;

    // 类型名称
    private String name;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;
}
