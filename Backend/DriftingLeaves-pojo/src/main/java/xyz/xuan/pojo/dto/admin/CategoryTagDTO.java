package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分类与标签的新增和编辑表单
 */
@Data
public class CategoryTagDTO {

    // 分类或标签名称
    @NotBlank
    @Size(max = 64)
    private String name;

    // 网址别名，各段之间用单个短横线连接
    @NotBlank
    @Size(max = 128)
    @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*")
    private String slug;
}
