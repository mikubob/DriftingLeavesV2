package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台经历详情，含可编辑的 Markdown 原文
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ExperienceDetailVO extends ExperienceListVO {

    // Markdown 详情
    private String contentMd;
}
