package xyz.xuan.server.utils;

import lombok.experimental.UtilityClass;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.FileUtils;
import xyz.xuan.server.properties.ImageProperties;
import lombok.Data;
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
     * 通过校验的图片信息
     */
    @Data
    public static class ImageInfo {

        // 去除路径和首尾空白的原文件名
        private final String originalName;

        // 文件扩展名
        private final String extension;

        // 图片的媒体类型
        private final String mimeType;

        // 图片宽度，单位为像素
        private final int width;

        // 图片高度，单位为像素
        private final int height;
    }

    /**
     * 校验图片大小、格式、尺寸和文件内容
     *
     * @param uploadedImage 上传图片
     * @return 实际图片信息
     * @throws BusinessException 文件无效或超限
     */
    public ImageInfo validateUploadedImage(MultipartFile uploadedImage) {
        if (uploadedImage == null || uploadedImage.isEmpty()) {
            throw new BusinessException(400, "上传图片不能为空");
        }
        long maxSizeBytes = imageProperties.getMaxSize().toBytes();
        if (uploadedImage.getSize() > maxSizeBytes) {
            throw new BusinessException(400, "图片大小超过限制");
        }
        String originalName = FileUtils.getOriginalName(uploadedImage.getOriginalFilename());
        String extension = FileUtils.getExtension(originalName);
        String imageFormat = extension;
        if ("jpg".equals(extension)) {
            imageFormat = "jpeg";
        }
        boolean formatAllowed = imageProperties.getAllowedFormats().contains(imageFormat);
        if (!formatAllowed) {
            throw new BusinessException(400, "不支持的图片格式");
        }
        // 文件实际格式必须与扩展名一致
        try (InputStream input = uploadedImage.getInputStream();
             MemoryCacheImageInputStream imageInputStream = new MemoryCacheImageInputStream(input)) {
            Iterator<ImageReader> imageReaders = ImageIO.getImageReaders(imageInputStream);
            if (!imageReaders.hasNext()) {
                throw new BusinessException(400, "无法识别图片");
            }
            ImageReader imageReader = imageReaders.next();
            try {
                if (!imageFormat.equalsIgnoreCase(imageReader.getFormatName())) {
                    throw new BusinessException(400, "图片格式与扩展名不符");
                }
                imageReader.setInput(imageInputStream, true, true);
                int width = imageReader.getWidth(0);
                int height = imageReader.getHeight(0);
                int maxDimension = imageProperties.getMaxDimension();
                if (width <= 0 || width > maxDimension) {
                    throw new BusinessException(400, "图片尺寸超过限制");
                }
                if (height <= 0 || height > maxDimension) {
                    throw new BusinessException(400, "图片尺寸超过限制");
                }
                // 解码前限制总像素数，避免大图占用过多内存
                long pixelCount = (long) width * height;
                if (pixelCount > imageProperties.getMaxPixels()) {
                    throw new BusinessException(400, "图片尺寸超过限制");
                }
                imageReader.read(0);
                return new ImageInfo(originalName, extension, "image/" + imageFormat, width, height);
            } finally {
                imageReader.dispose();
            }
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException exception) {
            throw new BusinessException(400, "图片内容无效");
        }
    }
}
