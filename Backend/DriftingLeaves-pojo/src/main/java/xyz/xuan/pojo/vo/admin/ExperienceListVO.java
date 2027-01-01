package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 后台经历分页列表项
 */
@Data
public class ExperienceListVO {

    // 经历 ID
    private Long id;

    // 经历类型 ID
    private Long typeId;

    // 标题
    private String title;

    // 副标题
    private String subtitle;

    // Logo 对象键
    private String logo;

    // Logo 预览地址，文件删除后为空
    private String logoUrl;

    // HTTP(S) 外链
    private String externalUrl;

    // 开始日期
    private LocalDate startDate;

    // 结束日期，空表示至今
    private LocalDate endDate;

    // 类型内显示顺序
    private Integer orderNum;

    // 显示状态，1 显示，0 隐藏
    private Integer isVisible;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
