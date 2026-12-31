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
     * 验证正文过滤后保留排版、代码样式和图片对象键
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
     * 验证正文过滤会移除脚本、事件属性和非法地址
     */
    @Test
    void sanitizeHtml() {
        String html = MarkdownUtils.sanitizeHtml("""
                <script>alert(1)</script><a href="javascript:alert(1)">链接</a>
                <img src="data:text/html,example" onerror="alert(1)">
                <img src="../private/image.png"><img src="https://img.example.com/cover.png">
                """);
        assertThat(html).contains("链接", "https://img.example.com/cover.png")
                .doesNotContain("script", "onerror", "alert", "data:", "../");
    }

    /**
     * 验证原始文件名、存储文件名和对象键的处理规则
     */
    @Test
    void verifyFileNamesAndObjectKeys() {
        String originalName = FileUtils.getOriginalName("C:\\fakepath\\河岸.01.PNG");
        assertThat(originalName).isEqualTo("河岸.01.PNG");
        assertThat(FileUtils.getExtension(originalName)).isEqualTo("png");
        String storedFilename = FileUtils.generateStoredName("PNG");
        assertThat(storedFilename).matches("[0-9a-f]{32}\\.png");
        assertThat(FileUtils.getStoredName("articles/content/" + storedFilename)).isEqualTo(storedFilename);
        assertThat(FileUtils.getStoredName(storedFilename)).isEqualTo(storedFilename);
        assertThat(FileUtils.isValidObjectKey("a".repeat(255))).isTrue();
        assertThat(FileUtils.isValidObjectKey("a".repeat(256))).isFalse();
        for (String invalidObjectKey : new String[]{"../a.png", "a//b", "a\\b", "/a.png", "https://example.com/a",
                "a.png?signature=1", "a/%2e%2e/b", "a/"}) {
            assertThat(FileUtils.isValidObjectKey(invalidObjectKey)).as(invalidObjectKey).isFalse();
        }
        assertThatThrownBy(() -> FileUtils.getOriginalName("bad\0.png")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FileUtils.generateStoredName("../png")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FileUtils.generateStoredName(null)).isInstanceOf(BusinessException.class);
    }

    /**
     * 验证图片格式与扩展名一致且尺寸和大小未超限
     *
     * @throws IOException 创建测试图片失败
     */
    @Test
    void validateImage() throws IOException {
        BufferedImage image = new BufferedImage(5, 3, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        byte[] pngBytes = output.toByteArray();
        MockMultipartFile uploadedImage = new MockMultipartFile("file", "/tmp/ river.PNG ",
                "application/octet-stream", pngBytes);
        ImageProperties imageProperties = new ImageProperties();
        imageProperties.setMaxSize(DataSize.ofBytes(pngBytes.length));
        imageProperties.setMaxDimension(5);
        imageProperties.setMaxPixels(15);
        imageProperties.setAllowedFormats(Set.of("png", "jpeg"));
        ImageUtils imageUtils = new ImageUtils(imageProperties);
        assertThat(imageUtils.validateUploadedImage(uploadedImage))
                .isEqualTo(new ImageUtils.ImageInfo("river.PNG", "png", "image/png", 5, 3));

        MockMultipartFile mismatchedImage = new MockMultipartFile("file", "river.jpg", "image/jpeg", pngBytes);
        MockMultipartFile truncatedImage = new MockMultipartFile("file", "river.png", "image/png",
                Arrays.copyOf(pngBytes, 33));
        assertThatThrownBy(() -> imageUtils.validateUploadedImage(mismatchedImage))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> imageUtils.validateUploadedImage(truncatedImage))
                .isInstanceOf(BusinessException.class);

        imageProperties.setMaxSize(DataSize.ofBytes(pngBytes.length - 1));
        assertThatThrownBy(() -> imageUtils.validateUploadedImage(uploadedImage)).hasMessage("图片大小超过限制");
        imageProperties.setMaxSize(DataSize.ofBytes(pngBytes.length));
        imageProperties.setMaxDimension(4);
        assertThatThrownBy(() -> imageUtils.validateUploadedImage(uploadedImage)).hasMessage("图片尺寸超过限制");
        imageProperties.setMaxDimension(5);
        imageProperties.setMaxPixels(14);
        assertThatThrownBy(() -> imageUtils.validateUploadedImage(uploadedImage)).hasMessage("图片尺寸超过限制");
        imageProperties.setAllowedFormats(Set.of("jpeg"));
        assertThatThrownBy(() -> imageUtils.validateUploadedImage(uploadedImage)).hasMessage("不支持的图片格式");
    }
}
