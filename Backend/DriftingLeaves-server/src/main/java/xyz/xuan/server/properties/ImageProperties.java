package xyz.xuan.server.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import java.util.Set;

/**
 * 图片上传限制
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "app.image")
public class ImageProperties {

    // 单张图片大小上限
    @NotNull
    private DataSize maxSize;

    // 宽度和高度的像素上限
    @Positive
    private int maxDimension;

    // 单张图片的总像素上限
    @Positive
    private long maxPixels;

    // 允许解码的格式，jpg 和 jpeg 统一使用 jpeg
    @NotEmpty
    private Set<@Pattern(regexp = "jpeg|png|gif|webp") String> allowedFormats;

    /**
     * 校验图片大小上限
     *
     * @return 是否为正数
     */
    @AssertTrue(message = "图片大小上限必须大于零")
    public boolean isMaxSizeValid() {
        return maxSize != null && maxSize.toBytes() > 0;
    }
}
