package xyz.xuan.pojo.vo.blog;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 按首次发布时间归档的文章
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleArchiveVO extends ArticleLinkVO {

    // 首次发布时间
    private LocalDateTime publishTime;
}
