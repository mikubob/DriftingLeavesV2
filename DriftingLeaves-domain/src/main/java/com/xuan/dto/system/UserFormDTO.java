package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.auth.ProfileFieldsDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 后台账号表单，在资料之外允许管理员设置状态和角色。
 */
@Getter
public class UserFormDTO extends ProfileFieldsDTO {

    /**
     * 账号状态，0 停用、1 启用
     */
    @Min(0)
    @Max(1)
    @JsonSetter(nulls = Nulls.FAIL)
    @Setter
    private Integer status;

    /**
     * 本次选中的全部角色，编辑时省略则保留原角色，空数组表示清空
     */
    @Size(max = 100)
    private List<Long> roleIds;

    /**
     * 设置完整角色集合。
     *
     * @param roleIds 不重复的角色 ID 字符串列表
     */
    public void setRoleIds(List<String> roleIds) {
        this.roleIds = IdListDTO.parseIds(roleIds);
    }
}
