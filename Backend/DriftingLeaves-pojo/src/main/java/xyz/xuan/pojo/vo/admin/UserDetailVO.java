package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 用户资料及角色关联
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserDetailVO extends UserVO {

    // 已关联的角色 ID 列表，含停用角色
    private List<Long> roleIds;
}
