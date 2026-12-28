package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.entity.system.SysUser;
import com.xuan.model.system.GrantRow;
import com.xuan.vo.system.UserRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 账号 Mapper，负责账号读写、授权查询和删除前的归属检查。
 */
@Mapper
public interface UserMapper extends BaseMapper<SysUser> {

    /**
     * 查询启用账号的角色及操作权限，保留无角色的账号和无权限的角色。
     *
     * @param userId 账号 ID
     * @return 授权明细，账号停用或不存在时返回空列表
     */
    List<GrantRow> listGrants(@Param("userId") long userId);

    /**
     * 查询发言人署名需要的启用权限。
     *
     * @param userIds 当前页发言账号 ID
     * @return 发表文章、后台入口和全站审核标记所需的授权明细
     */
    List<GrantRow> listDiscussionGrants(@Param("userIds") List<Long> userIds);

    /**
     * 按账号分页，角色条件只用于筛选账号。
     *
     * @param page 分页参数
     * @param userId 账号 ID
     * @param keyword 字面匹配的关键词
     * @param roleId 已分配的角色 ID
     * @param status 账号状态
     * @return 当前页账号资料
     */
    Page<UserRowVO> pageUsers(Page<UserRowVO> page, @Param("userId") Long userId, @Param("keyword") String keyword,
                              @Param("roleId") Long roleId, @Param("status") Integer status);

    /**
     * 一次查出当前页所有账号的角色，包括已停用的角色。
     *
     * @param userIds 当前页账号 ID
     * @return 按账号和角色 ID 升序排列的角色摘要
     */
    List<UserRowVO.Role> listUserRoles(@Param("userIds") List<Long> userIds);

    /**
     * 保存历史前检查账号是否仍存在，停用账号仍保留关联。
     *
     * @param userId 采集时的账号 ID
     * @return 仍存在的账号 ID，已删除时为空
     */
    default Long findHistoryUserId(Long userId) {
        boolean userExists = exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, userId));
        return userExists ? userId : null;
    }

    /**
     * 检查这批账号名下是否还有文章、文件、评论或留言。
     *
     * @param userIds 目标账号 ID 列表
     * @return 是否存在阻止删除的归属记录
     */
    boolean hasOwnedContent(@Param("userIds") List<Long> userIds);
}
