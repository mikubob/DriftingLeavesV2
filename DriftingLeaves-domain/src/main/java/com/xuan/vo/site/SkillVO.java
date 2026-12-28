package com.xuan.vo.site;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 后台简历技能视图。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SkillVO extends PublicSkillVO {

    /**
     * 展示状态，0 隐藏，1 展示
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
