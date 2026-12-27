package com.xuan.service.system;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.system.UserCreateDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.dto.system.UserQueryDTO;
import com.xuan.entity.system.SysUser;
import com.xuan.vo.system.UserRowVO;

import java.util.List;

/**
 * 后台账号管理服务接口。
 */
public interface IUserService extends IService<SysUser> {

    /**
     * 分页查询账号及已分配的角色。
     *
     * @param queryDTO 账号筛选和分页参数
     * @return 账号分页结果
     */
    Page<UserRowVO> pageUsers(UserQueryDTO queryDTO);

    /**
     * 新增账号。没有选择角色时，账号默认无角色。
     *
     * @param createDTO 新增账号参数
     * @return 新增的账号
     */
    UserRowVO addUser(UserCreateDTO createDTO);

    /**
     * 修改账号资料、状态或分配角色。省略角色列表会保留原角色，传空数组会清空。
     *
     * @param userId 目标账号 ID
     * @param patchDTO 本次提交的资料和角色
     * @return 修改后的账号
     */
    UserRowVO updateUser(Long userId, UserPatchDTO patchDTO);

    /**
     * 批量启停账号。
     *
     * @param ids 账号 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    void batchUpdateStatus(List<Long> ids, Integer status);

    /**
     * 批量删除账号，保留浏览和操作记录。只要一个账号名下还有内容，整批都不删。
     *
     * @param ids 账号 ID 列表
     */
    void batchDeleteUsers(List<Long> ids);
}
