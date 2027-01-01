package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 友链分组新增和编辑表单
 */
@Data
public class FriendLinkGroupDTO {

    // 分组名称
    @NotBlank
    @Size(max = 64)
    private String name;
}
