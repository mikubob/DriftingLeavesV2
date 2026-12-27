package com.xuan.integration.audio;

import com.xuan.entity.media.BlogAudioMetadata;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.audio.exceptions.CannotReadException;
import org.jaudiotagger.audio.exceptions.InvalidAudioFrameException;
import org.jaudiotagger.audio.exceptions.ReadOnlyFileException;
import org.jaudiotagger.audio.ogg.util.OggPageHeader;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.TagException;
import org.jaudiotagger.tag.images.Artwork;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * 从音频副本读取时长、内嵌标签和附件，不改写原文件。
 */
@Component
public class AudioTagReader {

    /**
     * 解析得到的默认值和待校验的附件。
     */
    @Getter
    @AllArgsConstructor
    public static class Tags {

        /**
         * 标签、时长和解析状态
         */
        private final BlogAudioMetadata metadata;

        /**
         * 内嵌图片，缺失时为 null
         */
        private final byte[] cover;

        /**
         * 内嵌歌词，缺失时为 null
         */
        private final String lyric;
    }

    /**
     * 只把允许的扩展名交给解析器。原文件读取失败交给调用方处理，标签损坏则记录失败状态。
     *
     * @param source 调用方负责关闭的原文件流
     * @param extension 服务端确定的小写扩展名
     * @param size 原文件大小
     * @return 解析结果，未支持的编码不尝试提取标签
     * @throws IOException 读取原文件或处理临时副本失败
     */
    public Tags read(InputStream source, String extension, long size) throws IOException {
        // 1. OGG 是容器，先检查首个识别包，不能单凭后缀判断 Opus。
        BufferedInputStream input = new BufferedInputStream(source);
        String head = "ogg".equals(extension) ? oggHeader(input) : "";
        if ("aac".equals(extension) || "opus".equals(extension) || "OpusHead".equals(head)) {
            return failure("UNSUPPORTED", "UNSUPPORTED_CODEC");
        }
        if (!extension.matches("mp3|flac|m4a|ogg|wav")) {
            return failure("FAILED", "INVALID_FORMAT");
        }

        // 2. 标签库需要随机访问。使用独立的临时文件，避免整首音频常驻堆内存。
        Path copy = Files.createTempFile("dl-audio-", "." + extension);
        try {
            if (Files.copy(input, copy, StandardCopyOption.REPLACE_EXISTING) != size) {
                throw new IOException("音频长度不符");
            }
            try {
                if (head.startsWith("\177FLAC")) {
                    return readOggFlac(copy);
                }
                return extract(AudioFileIO.read(copy.toFile()), 0);
            } catch (Exception ex) {
                return failure("FAILED", "TAG_READ_FAILED");
            }
        } finally {
            Files.deleteIfExists(copy);
        }
    }

    /**
     * 跳过 Ogg 首页的分段表，读完后恢复流位置。
     *
     * @param input 带缓冲的原文件流
     * @return 首包的前八个字节，用于区分 Vorbis、Opus 和 FLAC
     * @throws IOException 文件被截断
     */
    private String oggHeader(BufferedInputStream input) throws IOException {
        input.mark(300);
        input.skipNBytes(26);
        int segments = input.read();
        if (segments < 1) {
            throw new IOException("缺少 Ogg 分段表");
        }
        input.skipNBytes(segments);
        String head = new String(input.readNBytes(8), StandardCharsets.US_ASCII);
        input.reset();
        return head;
    }

    /**
     * 标签库只直接识别 Ogg Vorbis。按页取出第一条 FLAC 流，交给同一个 FLAC 解析器。
     *
     * @param copy 已检查长度的 Ogg 临时副本
     * @return 内嵌标签和按采样数计算的时长
     * @throws IOException 临时文件读写失败
     * @throws CannotReadException 音频或页头不合法
     * @throws TagException 标签损坏
     * @throws ReadOnlyFileException 文件不可访问
     * @throws InvalidAudioFrameException 音频帧不合法
     */
    private Tags readOggFlac(Path copy) throws IOException, CannotReadException, TagException,
            ReadOnlyFileException, InvalidAudioFrameException {
        Path flac = Files.createTempFile("dl-audio-", ".flac");
        try {
            // 1. 首包前九字节是 Ogg FLAC 映射头，后面才是原生 FLAC 数据。
            double samples = 0;
            try (RandomAccessFile input = new RandomAccessFile(copy.toFile(), "r");
                 OutputStream output = Files.newOutputStream(flac)) {
                OggPageHeader page = OggPageHeader.read(input);
                int serial = page.getSerialNumber();
                byte[] buffer = new byte[OggPageHeader.MAXIMUM_PAGE_DATA_SIZE];
                int offset = 9;
                while (true) {
                    int length = page.getPageLength();
                    input.readFully(buffer, 0, length);
                    if (page.getSerialNumber() == serial) {
                        output.write(buffer, offset, length - offset);
                        offset = 0;
                        if (page.getAbsoluteGranulePosition() > 0) {
                            samples = page.getAbsoluteGranulePosition();
                        }
                        if ((page.getHeaderType() & 4) != 0) {
                            break;
                        }
                    }
                    page = OggPageHeader.read(input);
                }
            }

            // 2. 流式编码的 FLAC 头可能没有总采样数，改用 Ogg 的播放进度。
            return extract(AudioFileIO.read(flac.toFile()), samples);
        } finally {
            Files.deleteIfExists(flac);
        }
    }

    /**
     * 无标签时仍保留时长，单项标签损坏不影响其他可读字段。
     *
     * @param audio 已识别的音频
     * @param samples Ogg FLAC 的总采样数，其他格式传 0
     * @return 默认字段和原始附件
     */
    private Tags extract(AudioFile audio, double samples) {
        // 1. 先取毫秒精度的时长，界面显示的整秒随后按毫秒换算。
        BlogAudioMetadata row = BlogAudioMetadata.builder().parseStatus("READY").build();
        double seconds = samples > 0 ? samples / audio.getAudioHeader().getSampleRateAsNumber()
                : audio.getAudioHeader().getPreciseTrackLength();
        if (Double.isFinite(seconds) && seconds > 0 && seconds < 4294967296L) {
            row.setDurationMs(BigInteger.valueOf(Math.round(seconds * 1000)));
        }
        Tag tag = audio.getTag();
        if (tag == null) {
            row.setParseStatus("EMPTY");
            return new Tags(row, null, null);
        }

        // 2. 提取文本，图片只认内嵌内容，不跟随标签里的外部链接。
        row.setTitle(text(tag, FieldKey.TITLE, row));
        row.setArtist(text(tag, FieldKey.ARTIST, row));
        row.setAlbum(text(tag, FieldKey.ALBUM, row));
        String lyric = text(tag, FieldKey.LYRICS, row);
        byte[] cover = null;
        try {
            Artwork artwork = tag.getFirstArtwork();
            if (artwork != null && !artwork.isLinked()) {
                cover = artwork.getBinaryData();
            }
        } catch (RuntimeException ex) {
            row.setErrorCode("INVALID_COVER");
        }

        // 3. 编码器等无关标签不算曲目信息。
        if (row.getErrorCode() != null) {
            row.setParseStatus("PARTIAL");
        } else if (row.getTitle() == null && row.getArtist() == null && row.getAlbum() == null
                && lyric == null && cover == null) {
            row.setParseStatus("EMPTY");
        } else if (row.getDurationMs() == null) {
            row.setParseStatus("PARTIAL");
            row.setErrorCode("UNKNOWN_DURATION");
        }
        return new Tags(row, cover, lyric);
    }

    /**
     * 曲目信息按数据库列宽限制，歌词另按附件大小校验。
     *
     * @param tag 内嵌标签
     * @param key 要读取的字段
     * @param row 用于记录部分失败的解析结果
     * @return 去掉首尾空白的文本，缺失或不合法时为 null
     */
    private String text(Tag tag, FieldKey key, BlogAudioMetadata row) {
        try {
            String value = tag.getFirst(key);
            if (value == null || value.isBlank()) {
                return null;
            }
            value = value.strip();
            if (key == FieldKey.LYRICS || (value.length() <= 200 && value.codePoints().noneMatch(Character::isISOControl))) {
                return value;
            }
        } catch (RuntimeException ex) {
            // 标签库可能只在访问这个字段时才尝试解码。
        }
        row.setErrorCode("INVALID_TAG");
        return null;
    }

    /**
     * 失败信息只保留安全分类，不记录解析器抛出的路径或标签原文。
     *
     * @param status 解析状态
     * @param code 错误分类
     * @return 不带附件的解析结果
     */
    public Tags failure(String status, String code) {
        return new Tags(BlogAudioMetadata.builder().parseStatus(status).errorCode(code).build(), null, null);
    }
}
