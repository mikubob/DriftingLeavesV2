package com.xuan.service.media.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.media.MusicFormDTO;
import com.xuan.dto.media.MusicQueryDTO;
import com.xuan.entity.media.BlogFile;
import com.xuan.entity.media.BlogMusic;
import com.xuan.mapper.media.MusicMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import com.xuan.service.media.IAudioMetadataService;
import com.xuan.service.media.IMediaReferenceService;
import com.xuan.service.media.IMusicService;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.media.AdminTrackVO;
import com.xuan.vo.media.AudioMetadataVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 曲库存储每首曲目的生效值，解析结果只在保存时参与合并。
 */
@Service
@RequiredArgsConstructor
public class MusicServiceImpl implements IMusicService {

    private final MusicMapper musicMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IMediaReferenceService mediaReferenceService;
    private final IAudioMetadataService audioMetadataService;
    private final JsonMapper jsonMapper;

    /**
     * 后台按保存的曲目资料搜索，包含隐藏项。
     *
     * @param musicQueryDTO 曲库筛选条件
     * @return 当前页的曲目
     */
    @Override
    public IPage<AdminTrackVO> pageMusicTracks(MusicQueryDTO musicQueryDTO) {
        // 1. 按已保存的曲名、歌手和专辑查询，保留隐藏曲目。
        saTokenAuthorization.requireAdminAll("blog:music:query");
        String keyword = LikeUtil.escape(musicQueryDTO.getKeyword());
        Long musicId = musicQueryDTO.getId();
        Page<BlogMusic> page = musicMapper.selectPage(
                new Page<>(musicQueryDTO.getPage(), musicQueryDTO.getPageSize()),
                new LambdaQueryWrapper<BlogMusic>()
                    .eq(musicId != null, BlogMusic::getMusicId, musicId)
                    .eq(musicQueryDTO.getStatus() != null, BlogMusic::getStatus, musicQueryDTO.getStatus())
                    .and(keyword != null, keywordQuery -> keywordQuery
                            .like(BlogMusic::getTitle, keyword)
                            .or()
                            .like(BlogMusic::getArtist, keyword)
                            .or()
                            .like(BlogMusic::getAlbum, keyword))
                    .orderByAsc(BlogMusic::getSortOrder, BlogMusic::getMusicId));

        // 2. 将每首曲目的覆盖项转换成字段列表。
        return page.convert(this::toAdminTrackVO);
    }

    /**
     * 新增独立曲目，可以和其他曲目共用音频。
     *
     * @param musicFormDTO 曲目表单
     * @return 含新 ID 和覆盖项的生效值
     */
    @Override
    @Transactional
    public AdminTrackVO addMusicTrack(MusicFormDTO musicFormDTO) {
        // 1. 合并本次表单和音频默认值，不修改共用该音频的其他曲目。
        saTokenAuthorization.requireAdminAll("blog:music:create");
        BlogMusic music = mergeMusicFields(musicFormDTO, null);

        // 2. 保存合并结果，连同生成的曲目 ID 一起返回。
        musicMapper.insert(music);
        return toAdminTrackVO(music);
    }

    /**
     * 修改曲目，显式写入可空字段，音频切换为外链时解除原文件关联。
     *
     * @param musicId 曲目 ID
     * @param musicFormDTO 曲目表单
     * @return 当前曲目的生效值
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminTrackVO updateMusicTrack(Long musicId, MusicFormDTO musicFormDTO) {
        // 1. 用原曲目补齐本次未提交的手动覆盖项。
        saTokenAuthorization.requireAdminAll("blog:music:update");
        BlogMusic music = mergeMusicFields(musicFormDTO, requireMusicTrack(musicId));

        // 2. 显式写入可空字段，切换到外链时清除原音频 ID。
        musicMapper.update(new BlogMusic(), new LambdaUpdateWrapper<BlogMusic>()
                .eq(BlogMusic::getMusicId, musicId)
                .set(BlogMusic::getTitle, music.getTitle())
                .set(BlogMusic::getArtist, music.getArtist())
                .set(BlogMusic::getAlbum, music.getAlbum())
                .set(BlogMusic::getDurationSeconds, music.getDurationSeconds())
                .set(BlogMusic::getAudioUrl, music.getAudioUrl())
                .set(BlogMusic::getAudioFileId, music.getAudioFileId())
                .set(BlogMusic::getCoverUrl, music.getCoverUrl())
                .set(BlogMusic::getLyricUrl, music.getLyricUrl())
                .set(BlogMusic::getLyricType, music.getLyricType())
                .set(BlogMusic::getOverrideFields, music.getOverrideFields())
                .set(BlogMusic::getSortOrder, music.getSortOrder())
                .set(BlogMusic::getStatus, music.getStatus()));

        // 3. 回读数据库维护的时间，曲目已被删除时返回 404。
        return toAdminTrackVO(requireMusicTrack(musicId));
    }

    /**
     * 本站音频的未覆盖项取最新解析结果，外链保留手填值。
     *
     * @param musicFormDTO 当前表单
     * @param originalMusic 原曲目，新增时为空
     * @return 已校验的生效值
     */
    private BlogMusic mergeMusicFields(MusicFormDTO musicFormDTO, BlogMusic originalMusic) {
        // 1. 校验原音频，读取解析结果。未解析或解析失败的音频也可以手填。
        BlogFile audioFile = mediaReferenceService.resolveMediaFile(musicFormDTO.getAudioUrl(), null, "SONG", null);
        AudioMetadataVO audioMetadata = null;
        if (audioFile != null) {
            boolean selfOnly = saTokenAuthorization.dataScope("blog:file:query") == DataScope.SELF;
            audioMetadata = audioMetadataService.getAudioMetadata(audioFile.getFileId(), selfOnly);
        }
        if (audioMetadata == null) {
            audioMetadata = new AudioMetadataVO();
        }
        List<String> overrideFields = musicFormDTO.getOverrideFields() == null
                ? getOverrideFields(originalMusic) : musicFormDTO.getOverrideFields();

        // 2. 已覆盖项没有传值时保留原值，显式 null 清空。空数组让本站音频恢复默认。
        BlogMusic music = originalMusic == null ? new BlogMusic() : originalMusic;
        music.setAudioUrl(musicFormDTO.getAudioUrl());
        music.setAudioFileId(audioFile == null ? null : audioFile.getFileId());
        music.setSortOrder(musicFormDTO.getSortOrder());
        music.setStatus(musicFormDTO.getStatus());
        music.setOverrideFields(jsonMapper.writeValueAsString(overrideFields));
        applyMusicForm(music, musicFormDTO);

        // 3. 只有本站音频才有解析结果，外链沿用手填值。
        if (audioFile != null) {
            applyAudioDefaults(music, audioFile, audioMetadata, overrideFields);
        }

        // 4. 最终值也受表字段限制，派生封面和歌词按当前文件权限复核。
        Long durationSeconds = music.getDurationSeconds();
        if (music.getTitle() == null || music.getTitle().isBlank() || music.getTitle().length() > 200
                || music.getArtist() != null && music.getArtist().length() > 200
                || music.getAlbum() != null && music.getAlbum().length() > 200
                || durationSeconds != null && (durationSeconds < 0 || durationSeconds > 4294967295L)) {
            throw new IllegalArgumentException("请检查曲名、歌手、专辑和时长");
        }
        checkMusicAttachments(music);
        return music;
    }

    /**
     * 只写入本次提交的曲目字段，保留未提交的手动值。
     *
     * @param music 本次保存的曲目
     * @param musicFormDTO 包含实际提交字段的表单
     */
    private void applyMusicForm(BlogMusic music, MusicFormDTO musicFormDTO) {
        // 1. 歌词地址和格式一起覆盖，避免新地址配上旧格式。
        Set<String> suppliedFields = musicFormDTO.getSuppliedFields();
        if (suppliedFields.contains("lyricUrl") != suppliedFields.contains("lyricType")
                || (musicFormDTO.getLyricUrl() == null) != (musicFormDTO.getLyricType() == null)) {
            throw new IllegalArgumentException("请同时填写或清空歌词地址和格式");
        }

        // 2. 区分未提交和显式清空，不能用非空判断代替字段检查。
        if (suppliedFields.contains("title")) {
            music.setTitle(musicFormDTO.getTitle());
        }
        if (suppliedFields.contains("artist")) {
            music.setArtist(musicFormDTO.getArtist());
        }
        if (suppliedFields.contains("album")) {
            music.setAlbum(musicFormDTO.getAlbum());
        }
        if (suppliedFields.contains("durationSeconds")) {
            music.setDurationSeconds(musicFormDTO.getDurationSeconds());
        }
        if (suppliedFields.contains("coverUrl")) {
            music.setCoverUrl(musicFormDTO.getCoverUrl());
        }
        if (suppliedFields.contains("lyricUrl")) {
            music.setLyricUrl(musicFormDTO.getLyricUrl());
            music.setLyricType(musicFormDTO.getLyricType());
        }
    }

    /**
     * 只为未手动覆盖的字段填入音频默认值。
     *
     * @param music 本次保存的曲目
     * @param audioFile 本站音频文件
     * @param audioMetadata 最新解析结果，未解析时各字段为空
     * @param overrideFields 需要保留手动值的字段名
     */
    private void applyAudioDefaults(BlogMusic music, BlogFile audioFile, AudioMetadataVO audioMetadata,
                                    List<String> overrideFields) {
        // 1. 标题必填，解析不到时用原文件名。
        if (!overrideFields.contains("TITLE")) {
            music.setTitle(audioMetadata.getTitle() == null || audioMetadata.getTitle().isBlank()
                    ? audioFile.getOriginalName() : audioMetadata.getTitle());
        }

        // 2. 其他字段允许为空，恢复默认时一并移除旧的手动值。
        if (!overrideFields.contains("ARTIST")) {
            music.setArtist(audioMetadata.getArtist());
        }
        if (!overrideFields.contains("ALBUM")) {
            music.setAlbum(audioMetadata.getAlbum());
        }
        if (!overrideFields.contains("DURATION")) {
            music.setDurationSeconds(audioMetadata.getDurationSeconds() == null
                    ? null : audioMetadata.getDurationSeconds().longValueExact());
        }
        if (!overrideFields.contains("COVER")) {
            music.setCoverUrl(audioMetadata.getCoverUrl());
        }
        if (!overrideFields.contains("LYRIC")) {
            music.setLyricUrl(audioMetadata.getLyricUrl());
            music.setLyricType(audioMetadata.getLyricType());
        }
    }

    /**
     * 歌词与格式成对使用，不能把音频、歌词和封面混用。
     *
     * @param music 合并后的曲目或重新展示的已保存曲目
     */
    private void checkMusicAttachments(BlogMusic music) {
        if (music.getCoverUrl() != null) {
            mediaReferenceService.resolveMediaFile(music.getCoverUrl(), null, "MUSIC_COVER", null);
        }
        if ((music.getLyricUrl() == null) != (music.getLyricType() == null)) {
            throw new IllegalArgumentException("歌词和格式必须配对");
        }
        if (music.getLyricUrl() != null) {
            mediaReferenceService.resolveMediaFile(music.getLyricUrl(), null, "LYRIC", music.getLyricType());
        }
    }

    /**
     * 只返回本曲保存的覆盖列表，不将 JSON 文本直接发给客户端。
     *
     * @param music 曲目
     * @return 解析后的字段名数组
     */
    private List<String> getOverrideFields(BlogMusic music) {
        return music == null || music.getOverrideFields() == null ? List.of()
                : Arrays.asList(jsonMapper.readValue(music.getOverrideFields(), String[].class));
    }

    /**
     * 读取保存的快照，重新解析不会直接修改曲库。
     *
     * @param music 已保存的曲目
     * @return 后台曲目
     */
    private AdminTrackVO toAdminTrackVO(BlogMusic music) {
        AdminTrackVO adminTrackVO = new AdminTrackVO();
        BeanUtil.copyProperties(music, adminTrackVO, "overrideFields");
        adminTrackVO.setOverrideFields(getOverrideFields(music));
        return adminTrackVO;
    }

    /**
     * 编辑前后核对目标，已删除时不能重建。
     *
     * @param musicId 曲目 ID
     * @return 当前曲目
     */
    private BlogMusic requireMusicTrack(Long musicId) {
        BlogMusic music = musicMapper.selectById(musicId);
        if (music == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "曲目不存在");
        }
        return music;
    }

    /**
     * 批量显隐，展示时按保存的地址复核原文件及附件。
     *
     * @param musicIds 所选曲目
     * @param status 0 隐藏，1 展示
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateMusicStatus(List<Long> musicIds, Integer status) {
        // 1. 只改状态，保留所有手动值和解析快照。
        saTokenAuthorization.requireAdminAll("blog:music:update");
        requireMusicTracks(musicIds);
        musicMapper.update(new BlogMusic(), new LambdaUpdateWrapper<BlogMusic>()
                .in(BlogMusic::getMusicId, musicIds)
                .ne(BlogMusic::getStatus, status)
                .set(BlogMusic::getStatus, status));

        // 2. 检查本事务看到的实际版本。任一文件失效，整批状态变化回滚。
        for (BlogMusic music : requireMusicTracks(musicIds)) {
            if (!status.equals(music.getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "曲目状态已变化");
            }
            if (status == 1) {
                BlogFile audioFile = mediaReferenceService.resolveMediaFile(music.getAudioUrl(), null, "SONG", null);
                if (!Objects.equals(music.getAudioFileId(), audioFile == null ? null : audioFile.getFileId())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "音频地址已变化");
                }
                checkMusicAttachments(music);
            }
        }
    }

    /**
     * 核齐当前批次，不允许部分成功。
     *
     * @param musicIds 所选曲目
     * @return 整批曲目
     */
    private List<BlogMusic> requireMusicTracks(List<Long> musicIds) {
        List<BlogMusic> musicTracks = musicIds.isEmpty() ? List.of() : musicMapper.selectByIds(musicIds);
        if (musicTracks.isEmpty() || musicTracks.size() != musicIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "曲目不存在");
        }
        return musicTracks;
    }

    /**
     * 完整排序独立于搜索条件和分页。
     *
     * @return 包含隐藏项的当前顺序
     */
    @Override
    public List<OrderItemVO> getMusicOrder() {
        saTokenAuthorization.requireAdminAll("blog:music:query", "blog:music:update");
        return musicMapper.selectList(new LambdaQueryWrapper<BlogMusic>()
                        .select(BlogMusic::getMusicId, BlogMusic::getTitle, BlogMusic::getSortOrder)
                        .orderByAsc(BlogMusic::getSortOrder, BlogMusic::getMusicId))
                .stream()
                .map(music -> new OrderItemVO(music.getMusicId(), music.getTitle(), music.getSortOrder()))
                .toList();
    }

    /**
     * 按提交顺序从零重排，写入前后核对全量集合。
     *
     * @param musicIds 含隐藏曲目的完整顺序
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateMusicOrder(List<Long> musicIds) {
        saTokenAuthorization.requireAdminAll("blog:music:update");

        // 1. 提交的顺序必须覆盖全部曲目，包括隐藏项。
        checkMusicOrder(musicIds);
        musicMapper.updateMusicOrder(musicIds);

        // 2. 写入后发现曲目有增删时，回滚本次排序。
        checkMusicOrder(musicIds);
    }

    /**
     * 拒绝过期的列表、重复项和遗漏项。
     *
     * @param musicIds 客户端提交的完整顺序
     */
    private void checkMusicOrder(List<Long> musicIds) {
        List<Long> currentMusicIds = musicMapper.selectObjs(new LambdaQueryWrapper<BlogMusic>()
                .select(BlogMusic::getMusicId));
        if (musicIds.isEmpty() || musicIds.size() != currentMusicIds.size()
                || !new HashSet<>(musicIds).containsAll(currentMusicIds)) {
            throw new IllegalArgumentException("请提交全部曲目 ID，每项恰好一次");
        }
    }

    /**
     * 只移出曲库，保留音频、解析记录和派生附件。
     *
     * @param musicIds 曲目 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteMusicTracks(List<Long> musicIds) {
        // 1. 先核对曲库权限和整批曲目。
        saTokenAuthorization.requireAdminAll("blog:music:delete");
        requireMusicTracks(musicIds);

        // 2. 仅删除曲库记录，保留共用的源文件和解析结果。
        if (musicMapper.deleteByIds(musicIds) != musicIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "曲目不存在");
        }
    }
}
