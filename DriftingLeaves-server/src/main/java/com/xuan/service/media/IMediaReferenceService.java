package com.xuan.service.media;

import com.xuan.entity.media.BlogFile;
import com.xuan.vo.article.ArticleDetailVO;

/**
 * 核对文章、曲目对本站文件的引用及使用权限，外链仅检查地址格式。
 */
public interface IMediaReferenceService {

    /**
     * 校验封面和正文的实际附件，首次创建时不能借用其他文章的路径。
     *
     * @param articleId 已保存的文章 ID，新建为空
     * @param coverUrl 封面地址
     * @param markdownContent 正文
     */
    void checkArticleFiles(Long articleId, String coverUrl, String markdownContent);

    /**
     * 只核对本次预览的引用，其他图片已删除不妨碍打开仍有效的附件。
     *
     * @param article 按作者授权读取的文章
     * @param fileId 要预览的文件
     * @return 匹配用途且可查询的原文件
     */
    BlogFile getArticleFile(ArticleDetailVO article, Long fileId);

    /**
     * 识别本站文章、曲目、展示图或配置桶的地址，核对存储对象。
     *
     * @param url 附件地址
     * @param articleId 文章 ID，音乐或新建文章为空
     * @param usage 表单位置要求的文件用途
     * @param lyricType 歌词格式，其他文件为空
     * @return 本站文件，普通外链返回空
     */
    BlogFile resolveMediaFile(String url, Long articleId, String usage, String lyricType);
}
