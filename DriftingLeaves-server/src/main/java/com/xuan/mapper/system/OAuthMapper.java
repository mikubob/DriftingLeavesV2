package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysUserOAuth;
import org.apache.ibatis.annotations.Mapper;

/**
 * 第三方账号绑定 Mapper。
 */
@Mapper
public interface OAuthMapper extends BaseMapper<SysUserOAuth> {
}
