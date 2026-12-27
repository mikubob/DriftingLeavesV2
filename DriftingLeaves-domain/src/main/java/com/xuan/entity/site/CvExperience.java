package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 简历经历实体类 - 记录教育、工作和项目经历的起止时间及展示内容。
 * 对应数据库表 {@code cv_experience}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("cv_experience")
public class CvExperience extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，经历ID
     */
    @TableId(value = "experience_id", type = IdType.AUTO)
    private Long experienceId;

    /**
     * 0教育 1工作或实习 2项目
     */
    @TableField("experience_type")
    private Integer experienceType;

    /**
     * 学校、公司或项目名称
     */
    @TableField("title")
    private String title;

    /**
     * 专业、职位或项目角色
     */
    @TableField("subtitle")
    private String subtitle;

    /**
     * 校徽或公司、项目图标URL
     */
    @TableField("logo_url")
    private String logoUrl;

    /**
     * Markdown内容；渲染后由应用过滤不安全HTML
     */
    @TableField("content")
    private String content;

    /**
     * 开始日期
     */
    @TableField("start_date")
    private LocalDate startDate;

    /**
     * 结束日期；NULL表示至今
     */
    @TableField("end_date")
    private LocalDate endDate;

    /**
     * 排序值，数值越小越靠前
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    @TableField("status")
    private Integer status;
}
