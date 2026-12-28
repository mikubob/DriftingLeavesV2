package com.xuan.validator.media;

import com.xuan.dto.media.FileUploadDTO;
import com.xuan.model.media.AudioAttachment;
import com.xuan.model.media.ValidatedFile;
import com.xuan.processor.media.AudioAttachmentProcessor;
import com.xuan.processor.media.ImageProcessor;
import com.xuan.properties.StorageProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 使用短静音样本、内存图片和歌词测试内容校验，不依赖本机播放器或外部服务。
 */
class FileUploadValidatorTest {

    private static final int MIB = 1024 * 1024;
    private final StorageProperties properties = new StorageProperties();
    private final ImageProcessor imageProcessor = new ImageProcessor(properties);
    private final FileUploadValidator validator = new FileUploadValidator(imageProcessor, new JsonMapper());
    private final AudioAttachmentProcessor attachments = new AudioAttachmentProcessor(imageProcessor, validator);
    private final FileUploadDTO uploadDTO = new FileUploadDTO();

    /**
     * 七种实际编码均可识别，截断头部、改名和公开标记不能通过。
     *
     * @param extension 由 60 毫秒单声道静音编码得到的样本扩展名
     */
    @ParameterizedTest
    @ValueSource(strings = {"mp3", "wav", "flac", "ogg", "opus", "m4a", "aac"})
    void recognizesAudio(String extension) throws Exception {
        byte[] bytes = new ClassPathResource("media/silence." + extension).getContentAsByteArray();
        ValidatedFile audio = validate(extension, bytes);
        assertThat(audio.getDirectory()).isEqualTo("private/audio/");
        assertThat(audio.getUsage()).isEqualTo("SONG");
        assertThat(audio.getSizeBytes()).isEqualTo(bytes.length);
        assertThat(audio.getMimeType()).startsWith("audio/");
        assertThatIllegalArgumentException().isThrownBy(() -> validate(extension, Arrays.copyOf(bytes, 12)));
        assertThatIllegalArgumentException().isThrownBy(() -> validate("wav".equals(extension) ? "mp3" : "wav", bytes));
        uploadDTO.setPublicImage("1");
        assertThatIllegalArgumentException().isThrownBy(() -> validate(extension, bytes));
        uploadDTO.setPublicImage("0");
        uploadDTO.setUsage("LYRIC");
        assertThatIllegalArgumentException().isThrownBy(() -> validate(extension, bytes));
    }

    /**
     * Ogg Opus 可以使用两种扩展名，Vorbis 不能伪装成 Opus。
     */
    @Test
    void distinguishesOpus() throws Exception {
        byte[] opus = new ClassPathResource("media/silence.opus").getContentAsByteArray();
        byte[] vorbis = new ClassPathResource("media/silence.ogg").getContentAsByteArray();
        assertThat(validate("ogg", opus).getMimeType()).isEqualTo("audio/ogg");
        assertThatIllegalArgumentException().isThrownBy(() -> validate("opus", vorbis));
        assertThatIllegalArgumentException().isThrownBy(() -> validate("ogg", Arrays.copyOf(vorbis, vorbis.length - 1)));
        assertThatIllegalArgumentException().isThrownBy(() -> validate("opus", Arrays.copyOf(opus, opus.length - 1)));
    }

    /**
     * 三种图片都要真正解码，不能仅凭签名或扩展名通过。
     */
    @Test
    void decodesImagesBeforeStorage() throws Exception {
        byte[] webp = Base64.getDecoder().decode(
                "UklGRjgAAABXRUJQVlA4ICwAAACQAQCdASoEAAQAAgA0JaACdLoAA5gA/vmTb/+QH/+QH/+QH/8gP+IXeyAwAA==");
        for (String extension : List.of("jpg", "jpeg", "webp", "png")) {
            byte[] data = "webp".equals(extension) ? webp : image(extension);
            ValidatedFile result = validate(extension, data);
            assertThat(result.getUsage()).isEqualTo("IMAGE");
            assertThat(result.getDirectory()).isEqualTo("private/images/");
            assertThatIllegalArgumentException().isThrownBy(() -> validate(extension, Arrays.copyOf(data, 20)));
            assertThatIllegalArgumentException().isThrownBy(() -> validate("png".equals(extension) ? "jpg" : "png", data));
        }
        for (String usage : List.of("ARTICLE_COVER", "ARTICLE_IMAGE", "MUSIC_COVER", "AVATAR",
                "LINK_AVATAR", "EXPERIENCE_LOGO", "ICON", "IMAGE")) {
            uploadDTO.setUsage(usage);
            assertThat(validate("webp", webp).getUsage()).isEqualTo(usage);
        }
        uploadDTO.setUsage("SONG");
        assertThatIllegalArgumentException().isThrownBy(() -> validate("webp", webp));
    }

    /**
     * 默认保留原图，开启压缩后只有更小且能解码的同格式图片替换原内容。
     */
    @Test
    void compressesOnlyWhenEnabled() throws Exception {
        byte[] png = Arrays.copyOf(image("png"), 10 * MIB);
        assertThat(validate("png", png).getSizeBytes()).isEqualTo(10 * MIB);
        properties.setCompressImages(true);
        ValidatedFile upload = validate("png", png);
        assertThat(upload.getSizeBytes()).isLessThan(png.length);
        assertThat(ImageIO.read(upload.openStream()).getWidth()).isEqualTo(10);
        assertThat(upload.getMimeType()).isEqualTo("image/png");
    }

    /**
     * 内嵌封面沿用上传图片的解码和压缩规则，歌词根据原文识别格式并校验内容。
     */
    @Test
    void appliesUploadRulesToAudioAttachments() throws Exception {
        properties.setCompressImages(true);
        byte[] png = Arrays.copyOf(image("png"), 1024);
        AudioAttachment cover = attachments.cover(png);
        assertThat(cover.getExtension()).isEqualTo("png");
        assertThat(cover.getMimeType()).isEqualTo("image/png");
        assertThat(cover.getBytes().length).isLessThan(png.length);
        assertThat(cover.getBytes()).isEqualTo(validate("png", png).getCompressed());
        assertThatIllegalArgumentException().isThrownBy(() -> attachments.cover(new byte[0]));

        assertThat(attachments.lyric("普通歌词").getExtension()).isEqualTo("txt");
        assertThat(attachments.lyric("[00:01.23]歌词").getExtension()).isEqualTo("lrc");
        AudioAttachment json = attachments.lyric("[{\"time\":0.5,\"text\":\"内容\"}]");
        assertThat(json.getExtension()).isEqualTo("json");
        assertThat(json.getMimeType()).isEqualTo("application/json");
        assertThatIllegalArgumentException().isThrownBy(() -> attachments.lyric("[{\"time\":-1,\"text\":\"内容\"}]"));
    }

    /**
     * 体积超限时必须先拒绝，不能先解码或读取整个音频。
     */
    @Test
    void limitsByType() throws Exception {
        byte[] lyric = new byte[MIB];
        Arrays.fill(lyric, (byte) 'a');
        assertThat(validate("txt", lyric).getSizeBytes()).isEqualTo(MIB);
        byte[] wav = new ClassPathResource("media/silence.wav").getContentAsByteArray();
        assertThat(validator.validate(sized("wav", wav, 128 * MIB), uploadDTO).getSizeBytes()).isEqualTo(128 * MIB);
        for (String extension : List.of("png", "wav", "txt")) {
            int limit = switch (extension) {
                case "png" -> 10 * MIB;
                case "wav" -> 128 * MIB;
                default -> MIB;
            };
            assertThatThrownBy(() -> validator.validate(sized(extension, wav, limit + 1), uploadDTO))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE));
        }
    }

    /**
     * 严格检查 UTF-8、时间戳、JSON 数组及每行字段，不允许尾随第二段 JSON。
     */
    @Test
    void checksLyricStructure() {
        assertThat(validate("txt", bytes("\uFEFF测试")).getUsage()).isEqualTo("LYRIC");
        assertThat(validate("lrc", bytes("[ar:歌手]\n[01:59.02]内容")).getMimeType()).isEqualTo("text/plain");
        assertThat(validate("json", bytes("[{\"time\":0.5,\"text\":\"内容\"}]")).getMimeType())
                .isEqualTo("application/json");
        for (byte[] invalid : List.of(bytes(" \n\t"), bytes("a\0b"), new byte[]{(byte) 0xff})) {
            assertThatIllegalArgumentException().isThrownBy(() -> validate("txt", invalid));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> validate("lrc", bytes("[01:60]内容")));
        for (String invalid : List.of("{}", "[]", "invalid", "[null]", "[{\"time\":-1,\"text\":\"a\"}]",
                "[{\"time\":1e400,\"text\":\"a\"}]", "[{\"time\":1,\"text\":0}]",
                "[{\"time\":0,\"text\":\"a\"}] []")) {
            assertThatIllegalArgumentException().isThrownBy(() -> validate("json", bytes(invalid)));
        }
    }

    /**
     * 原始文件名不能携带路径，声明类型也必须匹配。
     */
    @Test
    void rejectsUnsafeNamesAndMime() {
        for (String name : List.of("../x.txt", "C:\\test.txt", "a/b.txt", "a\nb.txt", ".txt", "a".repeat(252) + ".txt")) {
            assertThatIllegalArgumentException().isThrownBy(() -> validator.validate(
                    new MockMultipartFile("file", name, "text/plain", bytes("内容")), uploadDTO));
        }
        assertThatThrownBy(() -> validator.validate(new MockMultipartFile("file", "a.txt", "image/png",
                bytes("内容")), uploadDTO)).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
    }

    /**
     * 创建可完整解码的测试图片。
     *
     * @param extension 图片格式
     * @return 编码后的原图内容
     */
    private byte[] image(String extension) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(10, 4, BufferedImage.TYPE_INT_RGB), extension, output);
        return output.toByteArray();
    }

    /**
     * 按歌词上传要求编码文本。
     *
     * @param text 待测文本
     * @return UTF-8 字节数组
     */
    private byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 模拟没有声明 MIME 类型的文件上传。
     *
     * @param extension 文件扩展名
     * @param bytes 原始上传内容
     * @return 校验通过的文件信息
     */
    private ValidatedFile validate(String extension, byte[] bytes) {
        return validator.validate(new MockMultipartFile("file", "test." + extension, null, bytes), uploadDTO);
    }

    /**
     * 模拟容器统计的文件长度，不为检查上限额外分配 128 MiB 内存。
     *
     * @param extension 文件扩展名
     * @param bytes 用于识别格式的样本
     * @param size 模拟的上传字节数
     * @return 指定长度的测试文件
     */
    private MockMultipartFile sized(String extension, byte[] bytes, long size) {
        return new MockMultipartFile("file", "test." + extension, null, bytes) {
            /**
             * 返回指定的模拟文件长度。
             *
             * @return 模拟的上传字节数
             */
            @Override
            public long getSize() {
                return size;
            }
        };
    }
}
