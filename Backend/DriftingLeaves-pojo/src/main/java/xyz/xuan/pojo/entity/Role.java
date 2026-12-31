package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 角色
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("`role`")
public class Role extends BaseEntity {

    // 角色 ID
    private Long id;

    // 角色名称
    private String roleName;

    // 角色标识
    private String roleKey;

    // 角色状态，1 启用，0 禁用
    private Integer status;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 备注，编辑时允许清空
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
}
