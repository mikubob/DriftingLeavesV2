package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.FileRecord;
import xyz.xuan.server.mapper.FileRecordMapper;
import xyz.xuan.server.service.FileRecordService;
import org.springframework.stereotype.Service;

/**
 * 文件记录服务实现
 */
@Service("fileRecordService")
public class FileRecordServiceImpl extends ServiceImpl<FileRecordMapper, FileRecord> implements FileRecordService {
}
