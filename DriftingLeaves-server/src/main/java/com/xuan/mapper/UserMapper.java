package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 账号 Mapper，按登录名、邮箱或用户 ID 读取账号并更新登录信息。
 */
@Mapper
public interface UserMapper extends BaseMapper<SysUser> {
}
