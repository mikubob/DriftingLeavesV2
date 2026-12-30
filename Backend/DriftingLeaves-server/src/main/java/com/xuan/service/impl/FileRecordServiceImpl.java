package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.FileRecord;
import com.xuan.mapper.FileRecordMapper;
import com.xuan.service.FileRecordService;
import org.springframework.stereotype.Service;

/**
 * 文件记录服务实现
 */
@Service("fileRecordService")
public class FileRecordServiceImpl extends ServiceImpl<FileRecordMapper, FileRecord> implements FileRecordService {
}
