package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.SysOperationLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 后台操作日志 Mapper。
 */
@Mapper
public interface OperationLogMapper extends BaseMapper<SysOperationLog> {

    /**
     * 记录一次后台操作。
     *
     * @param operationLog 后台操作日志
     */
    void insertLog(SysOperationLog operationLog);
}
