package com.xuan.mapper;

import com.xuan.security.model.GrantRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 账号授权查询 Mapper。
 */
@Mapper
public interface GrantMapper {

    /**
     * 查询启用账号的角色及操作权限，保留无角色的账号和无权限的角色。
     *
     * @param userId 账号 ID
     * @return 授权明细，账号停用或不存在时返回空列表
     */
    List<GrantRow> listGrants(@Param("userId") long userId);
}
