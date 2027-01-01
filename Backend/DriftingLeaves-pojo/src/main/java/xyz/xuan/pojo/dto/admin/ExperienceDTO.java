package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.utils.UrlUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * 后台新增和编辑经历表单
 */
@Data
public class ExperienceDTO {

    // 经历类型 ID
    @NotNull
    @Positive
    private Long typeId;

    // 标题
    @NotBlank
    @Size(max = 200)
    private String title;

    // 副标题
    @Size(max = 200)
    private String subtitle;

    // 经历 Logo 对象键
    @Size(max = 512)
    private String logo;

    // Markdown 详情，保留排版空白
    private String contentMd;

    // HTTP(S) 外链
    @Size(max = 2048)
    private String externalUrl;

    // 开始日期
    @NotNull
    private LocalDate startDate;

    // 结束日期，空表示至今
    private LocalDate endDate;

    /**
     * 按 UTF-8 字节数校验 Markdown 详情
     *
     * @return 是否符合 TEXT 字段的容量限制
     */
    @AssertTrue
    public boolean isContentSizeValid() {
        return contentMd == null || contentMd.getBytes(StandardCharsets.UTF_8).length <= 65535;
    }

    /**
     * 校验可选外链
     *
     * @return 是否为空或有效的 HTTP(S) 地址
     */
    @AssertTrue
    public boolean isExternalUrlValid() {
        return StrUtil.isBlank(externalUrl) || UrlUtils.isHttpUrl(externalUrl.strip());
    }

    /**
     * 检查数据库日期范围，允许当天结束
     *
     * @return 起止日期是否有效
     */
    @AssertTrue
    public boolean isDateRangeValid() {
        if (startDate == null || startDate.getYear() < 1000 || startDate.getYear() > 9999) {
            return false;
        }
        if (endDate == null) {
            return true;
        }
        return endDate.getYear() <= 9999 && !endDate.isBefore(startDate);
    }
}
