package com.xuan.model.system;

import com.xuan.enumeration.DataScope;
import lombok.Data;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 单次请求内共享的账号授权快照，保留各项操作的最大数据范围。
 */
@Data
public final class Grants {

    /** 账号存在且已启用时为真，未分配角色不影响启用状态。 */
    private final boolean enabled;

    /** 去重后的有效角色码，保留查询顺序。 */
    private final List<String> roles;

    /** 按权限码合并的数据范围，未获授权的操作不在表内。 */
    private final Map<String, DataScope> permissions;

    /**
     * 合并同一账号的角色和权限，同一操作获得全站授权后不再缩小范围。
     *
     * @param rows 当前账号关联的角色和权限明细
     * @return 合并后的账号状态、角色码及各操作的数据范围
     */
    public static Grants fromRows(List<GrantRow> rows) {
        Set<String> roles = new LinkedHashSet<>();
        Map<String, DataScope> permissions = new HashMap<>();
        for (GrantRow row : rows) {
            // 1. 角色即使还没分配权限，也要出现在账号的角色列表里。
            String role = row.getRoleCode();
            if (role != null) {
                roles.add(role);
            }

            // 2. 按权限码分别计算范围。比如查文章能看全部，改文章仍可能只限本人。
            String code = row.getPermissionCode();
            if (code == null) {
                continue;
            }

            // 3. 同一项权限先后拿到 ALL 和 SELF 时，保留范围更大的 ALL。
            if ("ALL".equals(row.getDataScope())) {
                permissions.put(code, DataScope.ALL);
            } else {
                permissions.putIfAbsent(code, DataScope.SELF);
            }
        }

        // 4. 查询保留了没有角色的启用账号，所以只有查不到记录才表示账号不可用。
        return new Grants(!rows.isEmpty(), List.copyOf(roles), Map.copyOf(permissions));
    }
}
