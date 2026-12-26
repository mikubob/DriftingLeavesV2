package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xuan.vo.auth.UserVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 后台账号资料，额外回显已分配角色和最近登录地址。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserRowVO extends UserVO {

    /** 已分配的角色 ID，按主键升序排列。 */
    private List<String> roleIds;

    /** 全部已分配角色，包含后来停用的角色。 */
    private List<Role> roles;

    /** 最近登录 IP。 */
    private String lastLoginIp;

    /** 最近登录位置。 */
    private String lastLoginLocation;

    /**
     * 账号所属角色摘要，账号 ID 仅用于批量查询结果分组。
     *
     * @param userId 所属账号 ID
     * @param roleId 角色 ID
     * @param roleCode 角色码
     * @param roleName 角色名称
     * @param status 角色状态
     */
    public record Role(@JsonIgnore Long userId, @JsonFormat(shape = JsonFormat.Shape.STRING) Long roleId,
                       String roleCode, String roleName, Integer status) {}
}
