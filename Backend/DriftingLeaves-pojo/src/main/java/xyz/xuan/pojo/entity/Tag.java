package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 文章标签
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("tag")
public class Tag extends BaseEntity {

    // 标签 ID
    private Long id;

    // 标签名称
    private String tagName;

    // 标签网址别名
    private String slug;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 是否显示，1 显示，0 隐藏
    private Integer isVisible;
}
