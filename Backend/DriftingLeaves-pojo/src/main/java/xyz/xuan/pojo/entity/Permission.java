package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 操作权限
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("permission")
public class Permission extends BaseEntity {

    // 权限 ID
    private Long id;

    // 所属菜单 ID
    private Long menuId;

    // 权限说明
    private String permissionDesc;

    // 操作权限码
    private String permissionKey;

    // 权限状态，1 启用，0 禁用
    private Integer status;
}
