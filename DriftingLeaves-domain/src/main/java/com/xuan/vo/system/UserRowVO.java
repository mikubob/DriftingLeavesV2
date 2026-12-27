package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xuan.vo.auth.UserVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * <p>
 * 后台账号视图类 - 在账号资料中补充已分配的角色和最近登录地址。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserRowVO extends UserVO {

    /**
     * 已分配的角色ID，按主键升序排列
     */
    private List<String> roleIds;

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
     * <p>
     * 账号角色视图类 - 展示账号所属角色，账号ID仅用于批量查询时分组。
     * </p>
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
        @JsonFormat(shape = JsonFormat.Shape.STRING)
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
         * 角色状态
         */
        private Integer status;
    }
}
