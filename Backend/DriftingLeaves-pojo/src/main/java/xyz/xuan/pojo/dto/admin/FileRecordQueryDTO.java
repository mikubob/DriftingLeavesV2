package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;

import java.time.LocalDateTime;

/**
 * 文件分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FileRecordQueryDTO extends PageQuery {

    // 原文件名或存储文件名关键字
    @Size(max = 100)
    private String keyword;

    // 上传用途，空白表示不限
    @Pattern(regexp = "(ARTICLE_COVER|ARTICLE_CONTENT|USER_AVATAR|LINK_LOGO|SITE_LOGO|SITE_FAVICON|"
            + "OWNER_AVATAR|OWNER_BACKGROUND|SOCIAL_ICON|SOCIAL_QR|EXPERIENCE_LOGO|SKILL_ICON)?")
    private String purpose;

    // 上传起始时间，包含，未选择时省略
    private LocalDateTime startTime;

    // 上传结束时间，不包含，未选择时省略
    private LocalDateTime endTime;

    /**
     * 去除文件名关键字首尾空白
     *
     * @param keyword 文件名关键字
     */
    public void setKeyword(String keyword) {
        if (keyword != null) {
            keyword = keyword.strip();
        }
        this.keyword = keyword;
    }

    /**
     * 去除上传用途首尾空白
     *
     * @param purpose 上传用途
     */
    public void setPurpose(String purpose) {
        if (purpose != null) {
            purpose = purpose.strip();
        }
        this.purpose = purpose;
    }

    /**
     * 校验上传时间范围
     *
     * @return 只指定一端或未指定时通过，同时指定时起始时间须早于结束时间
     */
    @AssertTrue
    public boolean isTimeRangeValid() {
        if (startTime == null || endTime == null) {
            return true;
        }
        return startTime.isBefore(endTime);
    }
}
