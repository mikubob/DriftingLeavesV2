package xyz.xuan.server.utils;

import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.FileUtils;
import xyz.xuan.server.properties.ImageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;

/**
 * 上传图片校验
 */
@Component
@RequiredArgsConstructor
public class ImageUtils {

    private final ImageProperties imageProperties;

    /**
     * 解码确认的图片信息
     *
     * @param extension 文件扩展名
     * @param mimeType  媒体类型
     * @param width     图片宽度
     * @param height    图片高度
     */
    public record ImageInfo(String extension, String mimeType, int width, int height) {
    }

    /**
     * 按统一配置校验图片大小、格式和尺寸
     *
     * @param file 上传图片
     * @return 实际图片信息
     * @throws BusinessException 文件无效或超限
     */
    public ImageInfo validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "上传图片不能为空");
        }
        if (file.getSize() > imageProperties.getMaxSize().toBytes()) {
            throw new BusinessException(400, "图片大小超过限制");
        }
        String extension = FileUtils.getExtension(file.getOriginalFilename());
        String format = extension;
        if ("jpg".equals(extension)) {
            format = "jpeg";
        }
        if (!imageProperties.getAllowedFormats().contains(format)) {
            throw new BusinessException(400, "不支持的图片格式");
        }
        // 以文件内容识别格式，不依赖客户端提交的 Content-Type
        try (InputStream input = file.getInputStream();
             var stream = new MemoryCacheImageInputStream(input)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new BusinessException(400, "无法识别图片");
            }
            ImageReader reader = readers.next();
            try {
                if (!format.equalsIgnoreCase(reader.getFormatName())) {
                    throw new BusinessException(400, "图片格式与扩展名不符");
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int maxDimension = imageProperties.getMaxDimension();
                // 在解码前限制内存占用，使用长整型计算像素数
                if (width <= 0 || height <= 0 || width > maxDimension || height > maxDimension
                        || (long) width * height > imageProperties.getMaxPixels()) {
                    throw new BusinessException(400, "图片尺寸超过限制");
                }
                reader.read(0);
                return new ImageInfo(extension, "image/" + format, width, height);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException exception) {
            throw new BusinessException(400, "图片内容无效");
        }
    }
}
