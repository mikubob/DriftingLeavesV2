package com.xuan.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.system.SysOperationLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 后台操作日志 Mapper。
 */
@Mapper
public interface OperationLogMapper extends BaseMapper<SysOperationLog> {
}
