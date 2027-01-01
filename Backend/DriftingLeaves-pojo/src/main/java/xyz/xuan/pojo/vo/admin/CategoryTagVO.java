package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台分类与标签的列表项和详情
 */
@Data
public class CategoryTagVO {

    // 分类或标签 ID
    private Long id;

    // 分类或标签名称
    private String name;

    // 网址别名
    private String slug;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 显示状态，0 隐藏，1 显示
    private Integer isVisible;

    // 关联文章数，包含回收站中的文章
    private Long articleCount;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
