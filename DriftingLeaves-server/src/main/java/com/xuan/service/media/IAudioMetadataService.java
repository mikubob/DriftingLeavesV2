package com.xuan.service.media;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.media.BlogAudioMetadata;
import com.xuan.entity.media.BlogFile;
import com.xuan.vo.media.AudioMetadataVO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 管理音频默认值和解析产生的附件，不修改曲库中的生效值。
 */
public interface IAudioMetadataService extends IService<BlogAudioMetadata> {

    /**
     * 待登记的解析结果，事务失败时由调用方回收新文件。
     */
    @Getter
    @AllArgsConstructor
    class ParsedAudio {

        /**
         * 最近解析得到的默认值
         */
        private final BlogAudioMetadata metadata;

        /**
         * 本次已写入存储的封面和歌词
         */
        private final List<BlogFile> attachments;
    }

    /**
     * 读取上传内容，标签失败时仍返回可登记的状态。
     *
     * @param source 已校验的音频记录
     * @param upload 原始上传文件
     * @return 本次解析结果
     */
    ParsedAudio parseUpload(BlogFile source, MultipartFile upload);

    /**
     * 在登记或重新核对原文件的事务中替换解析结果。
     *
     * @param fileId 原音频 ID
     * @param audio 当前解析结果
     */
    void replaceAudioMetadata(Long fileId, ParsedAudio audio);

    /**
     * 只读取已授权音频的最近结果，附件单独校验范围。
     *
     * @param fileId 原音频 ID
     * @param self 是否限本人上传
     * @return 解析详情，尚未解析时为空
     */
    AudioMetadataVO getAudioMetadata(Long fileId, boolean self);

    /**
     * 重新读取原音频，要求查询与上传权限均覆盖该文件。
     *
     * @param fileId 原音频 ID
     * @return 最新解析结果
     */
    AudioMetadataVO reparseAudio(Long fileId);
}
