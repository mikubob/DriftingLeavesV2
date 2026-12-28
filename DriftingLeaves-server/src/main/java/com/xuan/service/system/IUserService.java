package com.xuan.service.system;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.system.UserCreateDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.dto.system.UserQueryDTO;
import com.xuan.vo.system.UserRowVO;

import java.util.List;

/**
 * 后台账号管理服务接口。
 */
public interface IUserService {

    /**
     * 分页查询账号及已分配的角色。
     *
     * @param userQueryDTO 账号筛选和分页参数
     * @return 账号分页结果
     */
    Page<UserRowVO> pageUsers(UserQueryDTO userQueryDTO);

    /**
     * 新增账号。没有选择角色时，账号默认无角色。
     *
     * @param userCreateDTO 新增账号参数
     * @return 新增的账号
     */
    UserRowVO addUser(UserCreateDTO userCreateDTO);

    /**
     * 修改账号资料、状态或分配角色。省略角色列表会保留原角色，传空数组会清空。
     *
     * @param userId 目标账号 ID
     * @param userPatchDTO 本次提交的资料和角色
     * @return 修改后的账号
     */
    UserRowVO updateUser(Long userId, UserPatchDTO userPatchDTO);

    /**
     * 批量启停账号，状态未变的账号保留原会话。
     * 若停用后无人能管理系统，整批回滚。提交后只注销状态发生变化的账号。
     *
     * @param userIds 非空且互不重复的账号 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    void batchUpdateUserStatus(List<Long> userIds, Integer status);

    /**
     * 批量删除账号，保留浏览和操作记录。只要一个账号名下还有内容，整批都不删。
     *
     * @param userIds 互不重复的账号 ID，任一目标缺失时整批回滚
     */
    void batchDeleteUsers(List<Long> userIds);
}
