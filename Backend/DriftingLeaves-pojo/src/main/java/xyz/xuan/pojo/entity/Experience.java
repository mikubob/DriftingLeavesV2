package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 简历经历
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("experience")
public class Experience extends BaseEntity {

    // 经历 ID
    private Long id;

    // 经历类型 ID
    private Long typeId;

    // 标题，如学校、公司或项目名称
    private String title;

    // 副标题，如专业、职位或项目角色
    private String subtitle;

    // Logo 的 OSS 对象键
    private String logo;

    // Markdown 详情
    private String contentMd;

    // 可选外部链接
    private String externalUrl;

    // 开始日期
    private LocalDate startDate;

    // 结束日期，空表示至今
    private LocalDate endDate;

    // 类型内显示顺序，数值越小越靠前
    private Integer orderNum;

    // 是否在 CV 展示，1 显示，0 隐藏
    private Integer isVisible;
}
