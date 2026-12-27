package com.xuan.integration.oss;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSException;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.GetObjectRequest;
import com.aliyun.oss.model.OSSObject;
import com.aliyun.oss.model.ObjectMetadata;
import lombok.Getter;

import java.io.IOException;
import java.io.InputStream;

/**
 * 阿里云 OSS 客户端，按文件库指定的对象键读写和删除文件。
 */
public final class AliOssClient {

    private final OSS ossClient;

    /**
     * 当前客户端写入的存储桶名称，供文件库记录实际存储位置。
     */
    @Getter
    private final String bucketName;

    /**
     * 初始化文件上传客户端。
     *
     * @param ossClient 应用共享的 OSS 客户端
     * @param bucketName 存储空间名称
     */
    public AliOssClient(OSS ossClient, String bucketName) {
        this.ossClient = ossClient;
        this.bucketName = bucketName;
    }

    /**
     * 按文件库生成的分区键流式上传，受限对象显式设置为私有。
     *
     * @param key 服务端生成的对象键
     * @param input 文件内容流
     * @param size 实际文件大小
     * @param mimeType 校验后的媒体类型
     */
    public void putFile(String key, InputStream input, long size, String mimeType) {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(size);
        metadata.setContentType(mimeType);
        metadata.setObjectAcl(key.startsWith("public/images/") && mimeType.startsWith("image/")
                ? CannedAccessControlList.PublicRead : CannedAccessControlList.Private);
        ossClient.putObject(bucketName, key, input, metadata);
    }

    /**
     * 按已授权的区间取对象，HEAD 只检查对象长度。
     *
     * @param key 存储键
     * @param size 文件库登记的总字节数
     * @param start 首字节位置
     * @param end 末字节位置
     * @param head 是否只检查可用性
     * @return 由调用方关闭的 OSS 内容流，HEAD 返回空流
     * @throws IOException 存储响应与请求不一致
     */
    public InputStream openFile(String key, long size, long start, long end, boolean head) throws IOException {
        // 1. 展示图探测不下载对象。
        if (head) {
            if (ossClient.getObjectMetadata(bucketName, key).getContentLength() != size) {
                throw new IOException("对象长度不符");
            }
            return InputStream.nullInputStream();
        }

        // 2. 直接请求所需区间，防止云端忽略 Range 后误发文件开头的内容。
        GetObjectRequest request = new GetObjectRequest(bucketName, key);
        if (start != 0 || end != size - 1) {
            request.setRange(start, end);
        }
        OSSObject object = ossClient.getObject(request);
        try {
            if (object.getObjectMetadata().getContentLength() != end - start + 1) {
                throw new IOException("对象区间长度不符");
            }
            return object.getObjectContent();
        } catch (IOException | RuntimeException ex) {
            object.close();
            throw ex;
        }
    }

    /**
     * 按存储键删除对象。仅忽略对象已不存在的错误，桶或权限异常交给调用方处理。
     *
     * @param key 本次生成的对象键
     */
    public void deleteFile(String key) {
        try {
            ossClient.deleteObject(bucketName, key);
        } catch (OSSException ex) {
            if (!"NoSuchKey".equals(ex.getErrorCode())) {
                throw ex;
            }
        }
    }
}
