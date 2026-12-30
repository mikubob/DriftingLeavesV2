package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 文章分类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("category")
public class Category extends BaseEntity {

    // 分类 ID
    private Long id;

    // 分类名称
    private String categoryName;

    // 分类网址别名
    private String slug;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 是否显示，1 显示，0 隐藏
    private Integer isVisible;
}
