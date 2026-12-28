package com.xuan.vo.site;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 后台站长名片视图。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminProfileVO extends ProfileVO {

    /**
     * 站长名片 ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long profileId;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
