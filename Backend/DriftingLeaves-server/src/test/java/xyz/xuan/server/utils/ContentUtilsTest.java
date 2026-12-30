package xyz.xuan.server.utils;

import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.FileUtils;
import xyz.xuan.common.utils.MarkdownUtils;
import xyz.xuan.server.properties.ImageProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 正文、文件名和图片校验测试
 */
class ContentUtilsTest {

    /**
     * 保留排版、代码样式和稳定图片键
     */
    @Test
    void renderMarkdown() {
        String html = MarkdownUtils.toHtml("""
                # 河岸
                ![插图](articles/content/7f3a9c2e.webp)
                [来源](https://example.com/article)

                ~~~java
                int count = 1;
                ~~~
                """);
        assertThat(html).contains("<h1>河岸</h1>", "src=\"articles/content/7f3a9c2e.webp\"",
                "href=\"https://example.com/article\"", "class=\"language-java\"");
        assertThat(MarkdownUtils.toHtml("  ")).isEmpty();
    }

    /**
     * 过滤脚本、事件属性和不允许的地址
     */
    @Test
    void sanitizeHtml() {
        String html = MarkdownUtils.sanitize("""
                <script>alert(1)</script><a href="javascript:alert(1)">链接</a>
                <img src="data:text/html,example" onerror="alert(1)">
                <img src="../private/image.png"><img src="https://img.example.com/cover.png">
                """);
        assertThat(html).contains("链接", "https://img.example.com/cover.png")
                .doesNotContain("script", "onerror", "alert", "data:", "../");
    }

    /**
     * 区分本地文件名、存储文件名和对象键
     */
    @Test
    void fileNames() {
        assertThat(FileUtils.getOriginalName("C:\\fakepath\\河岸.01.PNG")).isEqualTo("河岸.01.PNG");
        assertThat(FileUtils.getExtension("/tmp/河岸.01.PNG")).isEqualTo("png");
        String name = FileUtils.generateStoredName("PNG");
        assertThat(name).matches("[0-9a-f]{32}\\.png");
        assertThat(FileUtils.getStoredName("articles/content/" + name)).isEqualTo(name);
        assertThat(FileUtils.getStoredName(name)).isEqualTo(name);
        assertThat(FileUtils.isValidObjectKey("a".repeat(255))).isTrue();
        assertThat(FileUtils.isValidObjectKey("a".repeat(256))).isFalse();
        for (String key : new String[]{"../a.png", "a//b", "a\\b", "/a.png", "https://example.com/a",
                "a.png?signature=1", "a/%2e%2e/b", "a/"}) {
            assertThat(FileUtils.isValidObjectKey(key)).as(key).isFalse();
        }
        assertThatThrownBy(() -> FileUtils.getOriginalName("bad\0.png")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FileUtils.generateStoredName("../png")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FileUtils.generateStoredName(null)).isInstanceOf(BusinessException.class);
    }

    /**
     * 用真实文件内容判断格式，检查尺寸和大小边界
     *
     * @throws IOException 创建测试图片失败
     */
    @Test
    void validateImage() throws IOException {
        BufferedImage image = new BufferedImage(5, 3, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        byte[] png = output.toByteArray();
        var file = new MockMultipartFile("file", "river.PNG", "application/octet-stream", png);
        ImageProperties limits = new ImageProperties();
        limits.setMaxSize(DataSize.ofBytes(png.length));
        limits.setMaxDimension(5);
        limits.setMaxPixels(15);
        limits.setAllowedFormats(Set.of("png", "jpeg"));
        ImageUtils imageUtils = new ImageUtils(limits);
        assertThat(imageUtils.validate(file))
                .isEqualTo(new ImageUtils.ImageInfo("png", "image/png", 5, 3));

        var fake = new MockMultipartFile("file", "river.jpg", "image/jpeg", png);
        var broken = new MockMultipartFile("file", "river.png", "image/png", Arrays.copyOf(png, 33));
        assertThatThrownBy(() -> imageUtils.validate(fake)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> imageUtils.validate(broken)).isInstanceOf(BusinessException.class);

        limits.setMaxSize(DataSize.ofBytes(png.length - 1));
        assertThatThrownBy(() -> imageUtils.validate(file)).hasMessage("图片大小超过限制");
        limits.setMaxSize(DataSize.ofBytes(png.length));
        limits.setMaxDimension(4);
        assertThatThrownBy(() -> imageUtils.validate(file)).hasMessage("图片尺寸超过限制");
        limits.setMaxDimension(5);
        limits.setMaxPixels(14);
        assertThatThrownBy(() -> imageUtils.validate(file)).hasMessage("图片尺寸超过限制");
        limits.setAllowedFormats(Set.of("jpeg"));
        assertThatThrownBy(() -> imageUtils.validate(file)).hasMessage("不支持的图片格式");
    }
}
