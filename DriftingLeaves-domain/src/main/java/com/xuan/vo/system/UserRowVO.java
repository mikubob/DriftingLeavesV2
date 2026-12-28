package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xuan.vo.auth.UserVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * 在账号资料中补充已分配的角色和最近登录地址。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserRowVO extends UserVO {

    /**
     * 已分配的角色 ID，按主键升序排列
     */
    private List<Long> roleIds;

    /**
     * 全部已分配角色，包含后来停用的角色
     */
    private List<Role> roles;

    /**
     * 最近登录 IP
     */
    private String lastLoginIp;

    /**
     * 最近登录位置
     */
    private String lastLoginLocation;

    /**
     * 展示账号所属角色，账号 ID 仅用于批量查询时分组。
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Role {

        /**
         * 所属账号 ID
         */
        @JsonIgnore
        private Long userId;

        /**
         * 角色 ID
         */
        private Long roleId;

        /**
         * 角色码
         */
        private String roleCode;

        /**
         * 角色名称
         */
        private String roleName;

        /**
         * 角色状态，0 禁用，1 启用
         */
        private Integer status;
    }
}
