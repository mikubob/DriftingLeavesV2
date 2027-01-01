package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 文章编辑页回显的已有标签
 */
@Data
public class ArticleTagVO {

    // 标签 ID
    private Long id;

    // 标签名称
    private String name;

    // 是否显示，0 隐藏，1 显示
    private Integer isVisible;
}
