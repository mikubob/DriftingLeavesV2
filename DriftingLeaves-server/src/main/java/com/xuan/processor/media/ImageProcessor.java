package com.xuan.processor.media;

import com.xuan.properties.StorageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;

/**
 * 统一解码上传图片和音频内嵌封面，按存储配置决定是否重编码。
 */
@Component
@RequiredArgsConstructor
public class ImageProcessor {

    private static final int MAX_PIXELS = 24_000_000;

    private final StorageProperties storageProperties;

    /**
     * 先限制解码像素数，再完整读取图片。压缩不改变文件格式和尺寸。
     *
     * @param input 图片内容流
     * @param mime 预期图片类型
     * @param size 上传字节数
     * @return 更小的压缩版本，保留原图时为空
     * @throws IOException 图片无法读取
     */
    public byte[] validateAndCompress(InputStream input, String mime, long size) throws IOException {
        try (MemoryCacheImageInputStream stream = new MemoryCacheImageInputStream(input)) {
            // 1. 先检查图片格式和像素总数，再分配解码所需的内存。
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("无法识别图片");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                String format = mime.substring("image/".length());
                if (!format.equalsIgnoreCase(reader.getFormatName())
                        || (long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new IllegalArgumentException("图片格式或尺寸不合法");
                }

                // 2. 解码器可能在数据损坏时只给出警告，这类图片也不能入库。
                reader.addIIOReadWarningListener((source, warning) -> {
                    throw new IllegalArgumentException("图片数据损坏");
                });
                BufferedImage image = reader.read(0);

                // 3. WebP 保留原文件，其他图片仅在压缩后更小时替换。
                if (storageProperties.isCompressImages() && !"webp".equals(format)) {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    if (ImageIO.write(image, format, output) && output.size() < size) {
                        return output.toByteArray();
                    }
                }
                return null;
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("图片内容不合法");
        }
    }
}
