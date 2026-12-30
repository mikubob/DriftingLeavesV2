package com.xuan.utils;

import com.xuan.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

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
        for (String key : new String[]{"../a.png", "a//b", "a\\b", "/a.png", "https://example.com/a",
                "a.png?signature=1", "a/%2e%2e/b", "a/"}) {
            assertThat(FileUtils.isValidObjectKey(key)).as(key).isFalse();
        }
        assertThatThrownBy(() -> FileUtils.getOriginalName("bad\0.png")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FileUtils.generateStoredName("../png")).isInstanceOf(BusinessException.class);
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
        assertThat(ImageUtils.validate(file, png.length, 5, 15))
                .isEqualTo(new ImageUtils.ImageInfo("png", "image/png", 5, 3));
        assertThatThrownBy(() -> ImageUtils.validate(file, png.length - 1, 5, 15)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ImageUtils.validate(file, png.length, 4, 15)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ImageUtils.validate(file, png.length, 5, 14)).isInstanceOf(BusinessException.class);

        var fake = new MockMultipartFile("file", "river.jpg", "image/jpeg", png);
        var broken = new MockMultipartFile("file", "river.png", "image/png", Arrays.copyOf(png, 33));
        assertThatThrownBy(() -> ImageUtils.validate(fake, 1024, 5, 15)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ImageUtils.validate(broken, 1024, 5, 15)).isInstanceOf(BusinessException.class);
    }
}
