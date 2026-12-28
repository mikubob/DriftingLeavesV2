package com.xuan.service.media;

import com.xuan.entity.media.BlogFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文件存储服务接口，负责文件读写和对象清理。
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
     * 从指定位置开始读取，只检查可用性时返回空流。
     *
     * @param file 已获准读取的文件
     * @param start 起始字节，含该位置
     * @param end 结束字节，含该位置
     * @param head 是否仅检查可用性
     * @return 调用方须关闭的内容流，最多读取 end - start + 1 字节
     * @throws IOException 文件缺失或存储信息不符
     */
    InputStream openFile(BlogFile file, long start, long end, boolean head) throws IOException;

    /**
     * 上传或登记失败后尽力回收本次对象，不能掩盖原业务异常。
     *
     * @param file 本次新写入的对象
     */
    void discardFile(BlogFile file);

    /**
     * 删除指定位置的对象。对象已经不存在时视为成功。
     *
     * @param file 记录实际存储位置的文件信息
     * @throws IOException 清理失败
     */
    void deleteFile(BlogFile file) throws IOException;
}
