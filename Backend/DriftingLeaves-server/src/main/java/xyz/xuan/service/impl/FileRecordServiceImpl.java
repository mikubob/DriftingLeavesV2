package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.FileRecord;
import xyz.xuan.mapper.FileRecordMapper;
import xyz.xuan.service.FileRecordService;
import org.springframework.stereotype.Service;

/**
 * 文件记录服务实现
 */
@Service("fileRecordService")
public class FileRecordServiceImpl extends ServiceImpl<FileRecordMapper, FileRecord> implements FileRecordService {
}
