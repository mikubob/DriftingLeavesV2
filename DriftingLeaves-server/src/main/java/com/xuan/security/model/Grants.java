package com.xuan.security.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;
import java.util.Map;

/**
 * 账号授权快照，保存启用状态、角色码和各项操作的数据范围。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class Grants {

    /** 用于核对会话授权是否仍有效的版本号。 */
    private String version;

    /** 账号是否存在且处于启用状态。 */
    private boolean enabled;

    /** 去重后的有效角色码。 */
    private List<String> roles;

    /** 按权限码合并后的数据范围。 */
    private Map<String, DataScope> permissions;
}
