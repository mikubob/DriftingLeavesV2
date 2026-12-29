package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 记录教育、工作和项目经历的起止时间及展示内容。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cv_experience")
public class CvExperience extends BaseEntity {

    /**
     * 主键，经历 ID
     */
    @TableId(value = "experience_id", type = IdType.AUTO)
    private Long experienceId;

    /**
     * 0教育 1工作或实习 2项目
     */
    private Integer experienceType;

    /**
     * 学校、公司或项目名称
     */
    private String title;

    /**
     * 专业、职位或项目角色
     */
    private String subtitle;

    /**
     * 校徽或公司、项目图标URL
     */
    private String logoUrl;

    /**
     * Markdown内容；渲染后由应用过滤不安全HTML
     */
    private String content;

    /**
     * 开始日期
     */
    private LocalDate startDate;

    /**
     * 结束日期；NULL表示至今
     */
    private LocalDate endDate;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    private Integer status;
}
