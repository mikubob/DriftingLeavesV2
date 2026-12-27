package com.xuan.service.media;

import com.xuan.entity.BlogFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文件存储服务接口，负责写入文件和清理未入库的文件。
 */
public interface IFileStorageService {

    /**
     * 写入新对象并填入存储方式和桶名。
     *
     * @param file 待保存的文件记录
     * @param input 校验后的内容流，由调用方关闭
     * @throws IOException 文件读写失败
     */
    void storeFile(BlogFile file, InputStream input) throws IOException;

    /**
     * 清理本次上传未能入库的对象。
     *
     * @param file 本次上传的文件记录，包含实际写入的存储位置
     * @throws IOException 清理失败
     */
    void deleteUnregisteredFile(BlogFile file) throws IOException;
}
