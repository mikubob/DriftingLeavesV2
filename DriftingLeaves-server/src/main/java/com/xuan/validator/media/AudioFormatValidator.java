package com.xuan.validator.media;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 流式检查音频容器和音频帧，不读取内嵌标签内容。
 */
final class AudioFormatValidator {

    private static final int[] MPEG1_RATES = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] MPEG2_RATES = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private static final int[] SAMPLE_RATES = {44100, 48000, 32000};

    private AudioFormatValidator() {
    }

    /**
     * 按指定扩展名核验实际格式，长度取自已接收的文件。
     *
     * @param input 上传内容流
     * @param extension 小写扩展名
     * @param size 文件字节数
     * @throws IOException 读取失败或文件被截断
     */
    static void validate(InputStream input, String extension, long size) throws IOException {
        // 1. 按容器或帧结构校验，只有允许携带 ID3 标签的格式才跳过标签头。
        DataInputStream data = new DataInputStream(new BufferedInputStream(input));
        boolean valid = switch (extension) {
            case "wav" -> isWaveAudio(data, size);
            case "ogg", "opus" -> isOggAudio(data, "opus".equals(extension));
            case "m4a" -> isM4aAudio(data, size);
            case "mp3", "aac", "flac" -> {
                skipId3(data);
                // 2. MP3 和 AAC 首帧后还有内容时，再核对下一帧，避免只凭帧头通过校验。
                yield switch (extension) {
                    case "mp3" -> isMp3Frame(data) && (isAtEnd(data) || isMp3Frame(data));
                    case "aac" -> isAacFrame(data) && (isAtEnd(data) || isAacFrame(data));
                    default -> isFlacAudio(data);
                };
            }
            default -> false;
        };
        if (!valid) {
            throw new IllegalArgumentException("音频内容与文件类型不符");
        }
    }

    /**
     * 单帧文件可以在首帧结束，仍有内容时继续检查下一帧，避免把随机同步字认作音频。
     *
     * @param data 读完首帧的输入流
     * @return 是否已到文件末尾
     * @throws IOException 读取失败
     */
    private static boolean isAtEnd(DataInputStream data) throws IOException {
        data.mark(1);
        boolean end = data.read() == -1;
        data.reset();
        return end;
    }

    /**
     * 跳过可选的 ID3v2 标签，不把标签本身当成音频。
     *
     * @param data 音频输入流
     * @throws IOException 标签头或长度不合法
     */
    private static void skipId3(DataInputStream data) throws IOException {
        // 1. 没有标签时回到开头，避免跳过音频帧头。
        data.mark(10);
        if (!"ID3".equals(readCode(data, 3))) {
            data.reset();
            return;
        }

        // 2. 标签长度每字节只使用低七位，第四版还可能带有尾部标记。
        int version = data.readUnsignedByte();
        data.readUnsignedByte();
        int flags = data.readUnsignedByte();
        int length = 0;
        for (int i = 0; i < 4; i++) {
            int value = data.readUnsignedByte();
            if (value >= 128 || version < 2 || version > 4) {
                throw new IOException("标签头不合法");
            }
            length = (length << 7) | value;
        }
        data.skipNBytes(length + (version == 4 && (flags & 16) != 0 ? 10 : 0));
    }

    /**
     * 根据 MPEG 版本、码率和采样率核对首个完整的 Layer III 帧。
     *
     * @param data 跳过标签后的内容流
     * @return 首帧是否合法
     * @throws IOException 帧被截断
     */
    private static boolean isMp3Frame(DataInputStream data) throws IOException {
        // 1. 先核对同步字、版本和采样率索引，再查表计算帧长。
        int header = data.readInt();
        int version = (header >>> 19) & 3;
        int rate = (header >>> 12) & 15;
        int sample = (header >>> 10) & 3;
        if ((header & 0xffe60000) != 0xffe20000 || version == 1 || rate == 0 || rate == 15 || sample == 3) {
            return false;
        }
        int hz = SAMPLE_RATES[sample] >> (version == 3 ? 0 : version == 2 ? 1 : 2);
        int length = (version == 3 ? 144000 * MPEG1_RATES[rate] : 72000 * MPEG2_RATES[rate]) / hz;

        // 2. 文件流可以跳过末尾，必须实际读到帧的最后一个字节。
        data.skipNBytes(length + ((header >>> 9) & 1) - 5);
        data.readUnsignedByte();
        return true;
    }

    /**
     * 校验 ADTS 同步字、采样率和帧长，排除只有头部的文件。
     *
     * @param data 跳过标签后的内容流
     * @return 是否含完整 AAC 帧
     * @throws IOException 帧被截断
     */
    private static boolean isAacFrame(DataInputStream data) throws IOException {
        int header = data.readUnsignedShort();
        if ((header & 0xfff6) != 0xfff0 || ((data.readUnsignedByte() >>> 2) & 15) >= 13) {
            return false;
        }
        int length = ((data.readUnsignedShort() & 1023) << 3) | (data.readUnsignedByte() >>> 5);
        if (length <= ((header & 1) == 0 ? 9 : 7)) {
            return false;
        }
        data.skipNBytes(length - 7);
        data.readUnsignedByte();
        return true;
    }

    /**
     * 检查 FLAC 的 STREAMINFO 块，跳过其他元数据后核对音频帧同步字。
     *
     * @param data 跳过标签后的内容流
     * @return 是否含 FLAC 音频
     * @throws IOException 数据块不完整
     */
    private static boolean isFlacAudio(DataInputStream data) throws IOException {
        // 1. 首块必须是固定长度的流信息块。
        if (!"fLaC".equals(readCode(data, 4))) {
            return false;
        }
        int block = data.readInt();
        if ((block & 0x7fffffff) != 34 || data.readUnsignedShort() < 16) {
            return false;
        }
        data.skipNBytes(32);

        // 2. 跳过其余元数据块，检查第一个音频帧的同步字。
        while (block >= 0) {
            block = data.readInt();
            data.skipNBytes(block & 0xffffff);
        }
        return (data.readUnsignedShort() & 0xfffe) == 0xfff8 && data.readInt() != 0;
    }

    /**
     * 检查 Ogg 首个识别包和后续页，Opus 文件只接受 OpusHead。
     *
     * @param data 文件内容流
     * @param opus 是否限定 Opus 编码
     * @return 是否为支持的音频流
     * @throws IOException 识别页或音频页不完整
     */
    private static boolean isOggAudio(DataInputStream data, boolean opus) throws IOException {
        // 1. 从起始页识别编码，保留流编号，不能拿另一条流的数据凑成音频。
        if (!"OggS".equals(readCode(data, 4)) || data.readUnsignedByte() != 0 || data.readUnsignedByte() != 2) {
            return false;
        }
        data.skipNBytes(8);
        int serial = data.readInt();
        data.skipNBytes(8);
        int length = readPageLength(data);
        String head = readCode(data, 8);
        boolean valid = ("OpusHead".equals(head) && length >= 19)
                || (!opus && head.startsWith("\001vorbis") && length >= 30)
                || (!opus && head.startsWith("\177FLAC") && length >= 51);
        if (!valid) {
            return false;
        }
        data.skipNBytes(length - 8);

        // 2. 标签可以跨页。至少要读完一页有播放进度的音频，只有标识和标签时拒绝上传。
        while ("OggS".equals(readCode(data, 4)) && data.readUnsignedByte() == 0) {
            int flags = data.readUnsignedByte();
            long position = Long.reverseBytes(data.readLong());
            int stream = data.readInt();
            data.skipNBytes(8);
            int bytes = readPageLength(data);
            if (stream == serial && position > 0 && bytes > 0) {
                data.skipNBytes(bytes - 1);
                data.readUnsignedByte();
                return true;
            }
            if (stream == serial && (flags & 4) != 0) {
                return false;
            }
            data.skipNBytes(bytes);
        }
        return false;
    }

    /**
     * 按 Ogg 页头的分段表统计本页内容长度。
     *
     * @param data 已读到分段表的内容流
     * @return 页内所有分段的总字节数
     * @throws IOException 分段表不完整
     */
    private static int readPageLength(DataInputStream data) throws IOException {
        int segments = data.readUnsignedByte();
        int length = 0;
        for (int i = 0; i < segments; i++) {
            length += data.readUnsignedByte();
        }
        return length;
    }

    /**
     * 按 RIFF 小端长度遍历块，允许格式和数据之间存在其他块。
     *
     * @param data 文件内容流
     * @param size 文件大小
     * @return 是否同时具备有效的格式信息和非空音频数据
     * @throws IOException 数据块被截断
     */
    private static boolean isWaveAudio(DataInputStream data, long size) throws IOException {
        // 1. 容器声明的长度不能超过上传文件的实际大小。
        if (!"RIFF".equals(readCode(data, 4))) {
            return false;
        }
        long remaining = Integer.toUnsignedLong(Integer.reverseBytes(data.readInt())) - 4;
        if (remaining > size - 12 || !"WAVE".equals(readCode(data, 4))) {
            return false;
        }

        // 2. 按偶数字节对齐读取各块，只有格式块之后的非空数据块有效。
        boolean format = false;
        while (remaining >= 8) {
            String type = readCode(data, 4);
            long length = Integer.toUnsignedLong(Integer.reverseBytes(data.readInt()));
            if (length > remaining - 8) {
                return false;
            }
            if ("data".equals(type)) {
                return format && length > 0;
            }
            if ("fmt ".equals(type)) {
                if (length < 16 || data.readShort() == 0 || data.readShort() == 0 || data.readInt() == 0) {
                    return false;
                }
                format = true;
                data.skipNBytes(length - 8);
            } else {
                data.skipNBytes(length);
            }
            data.skipNBytes(length & 1);
            remaining -= 8 + length + (length & 1);
        }
        return false;
    }

    /**
     * 检查 MP4 容器中的音轨和媒体数据，拒绝只有品牌标记或带视频轨的文件。
     *
     * @param data 文件内容流
     * @param size 文件字节数
     * @return 是否为音频容器
     * @throws IOException 容器结构不完整
     */
    private static boolean isM4aAudio(DataInputStream data, long size) throws IOException {
        // 1. 每层只进入指定子容器，按父块的剩余长度限制读取范围。
        String[] containers = {"moov", "trak", "mdia"};
        long[] remaining = {size, 0, 0, 0};
        boolean brand = false;
        boolean audio = false;
        boolean media = false;
        int depth = 0;
        while (depth >= 0) {
            if (remaining[depth] == 0) {
                depth--;
                continue;
            }
            long length = Integer.toUnsignedLong(data.readInt());
            String type = readCode(data, 4);
            int header = length == 1 ? 16 : 8;
            if (length == 1) {
                length = data.readLong();
            } else if (length == 0) {
                length = remaining[depth];
            }
            if (length < header || length > remaining[depth]) {
                return false;
            }
            remaining[depth] -= length;
            long payload = length - header;
            if (depth < containers.length && containers[depth].equals(type)) {
                remaining[++depth] = payload;
                continue;
            }

            // 2. 顶层检查媒体数据，轨道内核对音频类型并排除视频。
            if (depth == 0) {
                brand |= "ftyp".equals(type) && payload >= 8;
                media |= "mdat".equals(type) && payload > 0;
            } else if (depth == 3 && "hdlr".equals(type) && payload >= 24) {
                data.skipNBytes(8);
                String handler = readCode(data, 4);
                if ("vide".equals(handler)) {
                    return false;
                }
                audio |= "soun".equals(handler);
                payload -= 12;
            }
            data.skipNBytes(payload);
        }
        return brand && audio && media;
    }

    /**
     * 读取定长容器标记，遇到文件末尾立即停止校验。
     *
     * @param data 文件内容流
     * @param length 标记的字节数
     * @return 容器标记
     * @throws IOException 标记不完整
     */
    private static String readCode(DataInputStream data, int length) throws IOException {
        byte[] bytes = new byte[length];
        data.readFully(bytes);
        return new String(bytes, StandardCharsets.US_ASCII);
    }
}
