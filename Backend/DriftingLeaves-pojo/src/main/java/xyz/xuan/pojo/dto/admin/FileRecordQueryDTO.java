package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;
import xyz.xuan.pojo.enums.UploadEnum;

import java.time.LocalDateTime;

/**
 * 文件分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FileRecordQueryDTO extends KeywordPageQuery {

    // 上传用途，空白表示不限
    private String purpose;

    // 上传起始时间，包含，未选择时省略
    private LocalDateTime startTime;

    // 上传结束时间，不包含，未选择时省略
    private LocalDateTime endTime;

    /**
     * 去除上传用途首尾空白
     *
     * @param purpose 上传用途
     */
    public void setPurpose(String purpose) {
        this.purpose = StrUtil.trim(purpose, 0, Character::isWhitespace);
    }

    /**
     * 校验文件筛选用途
     *
     * @return 未指定或与上传用途名称一致时通过
     */
    @AssertTrue
    public boolean isPurposeValid() {
        return StrUtil.isEmpty(purpose) || EnumUtil.contains(UploadEnum.class, purpose);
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
