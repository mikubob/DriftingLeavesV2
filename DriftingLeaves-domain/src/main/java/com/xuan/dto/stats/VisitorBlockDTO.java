package com.xuan.dto.stats;

import com.xuan.dto.BatchIdsDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 手动封禁表单，封禁必须明确选择永久或指定截止时刻。
 */
@Getter
public class VisitorBlockDTO extends BatchIdsDTO {

    /**
     * 目标状态，1 手动封禁，0 解除手动封禁
     */
    @NotNull
    @Min(0)
    @Max(1)
    @Setter
    private Integer isBlocked;

    /**
     * 按数据库时区填写的截止时刻，永久封禁显式传 null
     */
    private LocalDateTime blockedUntil;

    /**
     * 请求是否包含截止时刻字段
     */
    @Getter(AccessLevel.NONE)
    private boolean untilSpecified;

    /**
     * 区分未提交与显式传入 null。
     *
     * @return 是否提交了截止时刻字段
     */
    public boolean hasBlockedUntil() {
        return untilSpecified;
    }

    /**
     * 记录截止时刻是否提交，只有显式传入 null 才表示永久封禁。
     *
     * @param blockedUntil 本地时间，永久封禁传 null
     */
    public void setBlockedUntil(LocalDateTime blockedUntil) {
        untilSpecified = true;
        this.blockedUntil = blockedUntil;
    }
}
