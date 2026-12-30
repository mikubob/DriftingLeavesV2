package com.xuan.utils;

import com.xuan.exception.BusinessException;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * 上传图片校验
 */
public final class ImageUtils {

    private static final Set<String> FORMATS = Set.of("jpeg", "png", "gif", "webp");

    private ImageUtils() {
    }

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
     * 按上传用途校验图片大小、格式和尺寸
     *
     * @param file         上传图片
     * @param maxBytes     最大字节数
     * @param maxDimension 宽高上限
     * @param maxPixels    像素总数上限
     * @return 实际图片信息
     * @throws BusinessException 文件无效或超限
     */
    public static ImageInfo validate(MultipartFile file, long maxBytes, int maxDimension, long maxPixels) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "上传图片不能为空");
        }
        if (file.getSize() > maxBytes) {
            throw new BusinessException(400, "图片大小超过限制");
        }
        String extension = FileUtils.getExtension(file.getOriginalFilename());
        String format = "jpg".equals(extension) ? "jpeg" : extension;
        if (!FORMATS.contains(format)) {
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
                if (!format.equals(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new BusinessException(400, "图片格式与扩展名不符");
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                // 在解码前限制内存占用，使用长整型计算像素数
                if (width <= 0 || height <= 0 || width > maxDimension || height > maxDimension
                        || (long) width * height > maxPixels) {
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
