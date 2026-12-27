package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.entity.SysUser;
import com.xuan.security.model.GrantRow;
import com.xuan.vo.system.UserRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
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
     * 账号列表需要的字段。密码只查有没有设置，不读取哈希值。
     *
     * @param userId 账号 ID，用于批量查询所属角色
     * @param username 登录名
     * @param nickname 显示昵称
     * @param email 已绑定的邮箱
     * @param avatar 头像地址
     * @param intro 个人简介
     * @param status 账号状态，1 启用，0 停用
     * @param hasPassword 是否已设置本站密码
     * @param lastLoginIp 最近登录 IP 地址
     * @param lastLoginLocation 最近登录地点
     * @param lastLoginTime 最近登录时间
     * @param createTime 账号创建时间
     * @param updateTime 账号更新时间
     */
    record Profile(Long userId, String username, String nickname, String email, String avatar, String intro,
                   Integer status, boolean hasPassword, String lastLoginIp, String lastLoginLocation,
                   LocalDateTime lastLoginTime, LocalDateTime createTime, LocalDateTime updateTime) {
    }

    /**
     * 按账号分页，角色条件只用于筛选账号。
     *
     * @param page 分页参数
     * @param id 账号 ID
     * @param keyword 字面匹配的关键词
     * @param roleId 已分配的角色 ID
     * @param status 账号状态
     * @return 当前页账号资料
     */
    Page<Profile> pageUsers(Page<Profile> page, @Param("id") Long id, @Param("keyword") String keyword,
                            @Param("roleId") Long roleId, @Param("status") Integer status);

    /**
     * 一次查出当前页所有账号的角色，包括已停用的角色。
     *
     * @param ids 当前页账号 ID
     * @return 按账号和角色 ID 升序排列的角色摘要
     */
    List<UserRowVO.Role> listUserRoles(@Param("ids") List<Long> ids);

    /**
     * 锁定待修改账号，读取邮箱、头像和原状态。
     *
     * @param userId 目标账号 ID
     * @return 已锁定的账号，不存在时为空
     */
    SysUser selectForUpdate(@Param("userId") Long userId);

    /**
     * 按主键顺序锁定批量操作的账号。
     *
     * @param ids 目标账号 ID 列表
     * @return 账号主键和当前状态
     */
    List<SysUser> lockUsers(@Param("ids") List<Long> ids);

    /**
     * 保存浏览记录或日志前锁定账号，避免记录关联到刚被删除的账号。
     *
     * @param userId 采集时的账号 ID
     * @return 仍存在的账号 ID，已删除时为空
     */
    Long lockHistoryUser(@Param("userId") Long userId);

    /**
     * 检查这批账号名下是否还有文章、文件、评论或留言。
     *
     * @param ids 目标账号 ID 列表
     * @return 是否存在阻止删除的归属记录
     */
    boolean hasOwnedContent(@Param("ids") List<Long> ids);
}
