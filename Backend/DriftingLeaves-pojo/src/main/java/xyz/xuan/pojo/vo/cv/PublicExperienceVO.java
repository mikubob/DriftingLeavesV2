package xyz.xuan.pojo.vo.cv;

import lombok.Data;

import java.time.LocalDate;

/**
 * 简历公开经历
 */
@Data
public class PublicExperienceVO {

    // 经历 ID
    private Long id;

    // 标题
    private String title;

    // 副标题
    private String subtitle;

    // Logo 签名地址，文件删除后为空
    private String logo;

    // HTTP(S) 外链
    private String externalUrl;

    // 开始日期
    private LocalDate startDate;

    // 结束日期，空表示至今
    private LocalDate endDate;

    // 过滤后的 HTML 详情
    private String contentHtml;
}
