package com.xuan.service.media.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.entity.media.BlogAudioMetadata;
import com.xuan.entity.media.BlogFile;
import com.xuan.integration.audio.AudioTagReader.Tags;
import com.xuan.integration.audio.AudioTagReader;
import com.xuan.mapper.media.AudioMetadataMapper;
import com.xuan.mapper.media.FileMapper;
import com.xuan.model.media.AudioAttachment;
import com.xuan.model.media.ParsedAudio;
import com.xuan.processor.media.AudioAttachmentProcessor;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.service.media.IAudioMetadataService;
import com.xuan.service.media.IFileStorageService;
import com.xuan.vo.media.AudioMetadataVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 音频解析服务实现类，解析结果和新附件在同一事务中登记。
 */
@Service
@RequiredArgsConstructor
public class AudioMetadataServiceImpl implements IAudioMetadataService {

    private final AudioMetadataMapper audioMetadataMapper;
    private final AudioTagReader audioTagReader;
    private final AudioAttachmentProcessor audioAttachmentProcessor;
    private final FileMapper fileMapper;
    private final IFileStorageService fileStorageService;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SaTokenGrantCache saTokenGrantCache;
    private final TransactionTemplate transactionTemplate;
    private final Clock databaseClock;

    /**
     * 复用上传内容，避免从 OSS 再下载一次。解析失败不撤销已验证的原文件。
     *
     * @param source 原音频记录
     * @param upload 原始上传文件
     * @return 待登记的标签和附件
     */
    @Override
    public ParsedAudio parseUploadedAudio(BlogFile source, MultipartFile upload) {
        Tags tags;
        try (InputStream input = upload.getInputStream()) {
            tags = readTags(source, input);
        } catch (IOException | RuntimeException ex) {
            tags = audioTagReader.failure("FAILED", "TAG_READ_FAILED");
        }
        return prepareAudioAttachments(source, tags);
    }

    /**
     * 先检查两项权限的交集，读取结束后再核对原文件和权限。
     *
     * @param fileId 原音频 ID
     * @return 本次提交的解析结果
     */
    @Override
    public AudioMetadataVO reparseAudio(Long fileId) {
        // 1. 越权时不读存储，也不暴露文件类型。
        BlogFile source = findAudioFile(fileId);
        Tags tags;
        try (InputStream input = fileStorageService.openFile(source, 0,
                source.getSizeBytes().longValueExact() - 1, false)) {
            tags = readTags(source, input);
        } catch (IOException | RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "音频暂不可读");
        }

        // 2. 在写入事务外准备新附件，缩短事务时间。
        ParsedAudio audio = prepareAudioAttachments(source, tags);
        try {
            return transactionTemplate.execute(status -> {
                saTokenGrantCache.clearRequestGrants(StpUtil.getLoginIdAsLong());
                BlogFile current = findAudioFile(fileId);
                if (!source.getUploaderId().equals(current.getUploaderId())
                        || !source.getObjectKey().equals(current.getObjectKey())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "音频已变更");
                }
                replaceAudioMetadata(fileId, audio);
                return buildAudioMetadata(audio.getMetadata(), false);
            });
        } catch (RuntimeException ex) {
            // 3. 回滚时保留上次解析结果和附件，只回收本次新写入的对象。
            audio.getAttachments().forEach(fileStorageService::discardFile);
            throw ex;
        }
    }

    /**
     * 取上传和查询范围的交集，核对原文件的归属和类型。
     *
     * @param fileId 原音频 ID
     * @return 有权重新解析的音频
     */
    private BlogFile findAudioFile(Long fileId) {
        DataScope scope = saTokenAuthorization.dataScope(
                SecurityConst.ADMIN_ACCESS, "blog:file:query", "blog:file:upload");
        BlogFile file = fileMapper.selectOne(new LambdaQueryWrapper<BlogFile>()
                .eq(BlogFile::getFileId, fileId)
                .eq(scope == DataScope.SELF, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()));
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        if (!"SONG".equals(file.getUploadUsage()) || !file.getMimeType().startsWith("audio/")) {
            throw new IllegalArgumentException("只能重新解析音频");
        }
        return file;
    }

    /**
     * 只信任校验后生成的存储名。
     *
     * @param source 音频记录
     * @param input 原音频流
     * @return 原始解析结果
     * @throws IOException 音频读取失败
     */
    private Tags readTags(BlogFile source, InputStream input) throws IOException {
        String key = source.getObjectKey();
        return audioTagReader.read(input, key.substring(key.lastIndexOf('.') + 1), source.getSizeBytes().longValueExact());
    }

    /**
     * 封面和歌词独立校验，单个附件失败时仍保留其余识别结果。
     *
     * @param source 原文件，派生文件沿用它的上传者
     * @param tags 读取到的标签
     * @return 待入库的解析结果
     */
    private ParsedAudio prepareAudioAttachments(BlogFile source, Tags tags) {
        BlogAudioMetadata row = tags.getMetadata();
        List<BlogFile> attachments = new ArrayList<>(2);
        // 1. 封面写入失败时保留音频标签，继续处理歌词。
        if (tags.getCover() != null) {
            try {
                attachments.add(storeAudioAttachment(source, audioAttachmentProcessor.cover(tags.getCover()), true));
            } catch (IOException | RuntimeException ex) {
                row.setParseStatus("PARTIAL");
                row.setErrorCode("COVER_FAILED");
            }
        }

        // 2. 歌词保存成功后才登记格式，失败时保留已保存的封面。
        if (tags.getLyric() != null) {
            try {
                AudioAttachment lyric = audioAttachmentProcessor.lyric(tags.getLyric());
                attachments.add(storeAudioAttachment(source, lyric, false));
                row.setLyricType(lyric.getExtension());
            } catch (IOException | RuntimeException ex) {
                row.setParseStatus("PARTIAL");
                row.setErrorCode("LYRIC_FAILED");
            }
        }
        return new ParsedAudio(row, attachments);
    }

    /**
     * 只写受限分区，不能用标签内容指定文件名或公开地址。
     *
     * @param source 原音频
     * @param attachment 已通过上传规则的附件
     * @param cover 是否为封面
     * @return 新写入的对象信息
     * @throws IOException 附件写入失败
     */
    private BlogFile storeAudioAttachment(BlogFile source, AudioAttachment attachment, boolean cover)
            throws IOException {
        // 1. 派生文件沿用原音频的上传者，按用途分开保存。
        String suffix = "." + attachment.getExtension();
        String key = (cover ? "private/images/" : "private/lyrics/") + UUID.randomUUID() + suffix;
        BlogFile file = BlogFile.builder()
                .uploaderId(source.getUploaderId())
                .objectKey(key)
                .originalName((cover ? "cover" : "lyrics") + suffix)
                .uploadUsage(cover ? "MUSIC_COVER" : "LYRIC")
                .mimeType(attachment.getMimeType())
                .sizeBytes(BigInteger.valueOf(attachment.getBytes().length))
                .build();

        // 2. OSS 写入异常时尝试清理本次生成的对象，不影响原音频。
        try (InputStream input = new ByteArrayInputStream(attachment.getBytes())) {
            fileStorageService.storeFile(file, input);
        } catch (IOException | RuntimeException ex) {
            if ("oss".equals(file.getStorageType())) {
                fileStorageService.discardFile(file);
            }
            throw ex;
        }
        return file;
    }

    /**
     * 在原音频事务中保存本次解析结果，不修改曲目和已入库的附件。
     *
     * @param fileId 原音频 ID
     * @param audio 新的解析结果
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void replaceAudioMetadata(Long fileId, ParsedAudio audio) {
        // 1. 附件入库后才有 ID，再把 ID 写入本次解析结果。
        BlogAudioMetadata row = audio.getMetadata();
        for (BlogFile file : audio.getAttachments()) {
            if (fileMapper.insert(file) != 1) {
                throw new IllegalStateException("附件登记失败");
            }
            if ("MUSIC_COVER".equals(file.getUploadUsage())) {
                row.setCoverFileId(file.getFileId());
            } else {
                row.setLyricFileId(file.getFileId());
            }
        }

        // 2. 按原音频主键替换整行。本次未提取到的标签必须为空，不能沿用上次结果。
        row.setAudioFileId(fileId);
        row.setParserVersion("jaudiotagger-3.0.1-v1");
        row.setParsedAt(LocalDateTime.now(databaseClock));
        audioMetadataMapper.deleteById(fileId);
        if (audioMetadataMapper.insert(row) == 0) {
            throw new IllegalStateException("解析结果登记失败");
        }
    }

    /**
     * 文件详情只读最近一次结果。
     *
     * @param fileId 已核验的音频 ID
     * @param self 是否仅查看本人上传的附件
     * @return 未解析时返回 null
     */
    @Override
    public AudioMetadataVO getAudioMetadata(Long fileId, boolean self) {
        BlogAudioMetadata row = audioMetadataMapper.selectById(fileId);
        return row == null ? null : buildAudioMetadata(row, self);
    }

    /**
     * 按毫秒换算整秒，派生附件使用仍需核对曲目引用的路径。
     *
     * @param row 最近一次音频解析结果
     * @param self 是否只允许查看本人上传的附件
     * @return 可展示的音频信息
     */
    private AudioMetadataVO buildAudioMetadata(BlogAudioMetadata row, boolean self) {
        // 1. 保留最近一次解析的状态和原始时长，未识别的时长仍为空。
        AudioMetadataVO result = new AudioMetadataVO();
        result.setAudioFileId(row.getAudioFileId());
        result.setParseStatus(row.getParseStatus());
        result.setParserVersion(row.getParserVersion());
        result.setParsedAt(row.getParsedAt());
        result.setErrorCode(row.getErrorCode());
        result.setTitle(row.getTitle());
        result.setArtist(row.getArtist());
        result.setAlbum(row.getAlbum());
        result.setDurationMs(row.getDurationMs());
        if (row.getDurationMs() != null) {
            result.setDurationSeconds(row.getDurationMs().divide(BigInteger.valueOf(1000)));
        }

        // 2. 已删除或超出查询范围的附件，不返回 ID 和访问地址。
        if (isFileVisible(row.getCoverFileId(), self)) {
            result.setCoverFileId(row.getCoverFileId());
            result.setCoverUrl("/api/blog/music/files/" + row.getCoverFileId() + "/content");
        }
        if (isFileVisible(row.getLyricFileId(), self)) {
            result.setLyricFileId(row.getLyricFileId());
            result.setLyricUrl("/api/blog/music/files/" + row.getLyricFileId() + "/content");
            result.setLyricType(row.getLyricType());
        }
        return result;
    }

    /**
     * 派生附件也要按上传者限制，避免通过音频详情读到范围外的文件 ID。
     *
     * @param fileId 派生附件 ID
     * @param self 是否只查本人文件
     * @return 附件存在且可见时返回 true
     */
    private boolean isFileVisible(Long fileId, boolean self) {
        return fileId != null && fileMapper.exists(new LambdaQueryWrapper<BlogFile>()
                .eq(BlogFile::getFileId, fileId)
                .eq(self, BlogFile::getUploaderId, StpUtil.getLoginIdAsLong()));
    }
}
