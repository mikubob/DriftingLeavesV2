package com.xuan.service.article.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.article.ArticleQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.article.BlogArticleContent;
import com.xuan.mapper.article.ArticleContentMapper;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.article.ArticleTagMapper;
import com.xuan.processor.markdown.MarkdownProcessor;
import com.xuan.service.article.IArticleReadService;
import com.xuan.utils.LikeUtil;
import com.xuan.validator.article.ArticleVisibility;
import com.xuan.vo.article.ArticleLinkVO;
import com.xuan.vo.article.ArticleRowVO;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
import com.xuan.vo.article.PublicDetailVO;
import com.xuan.vo.article.PublicTagVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * 在同一公开范围内读取文章、导航与推荐，只有成功读取详情才累计阅读量。
 */
@Service
@RequiredArgsConstructor
public class ArticleReadServiceImpl implements IArticleReadService {

    /** 从文章原文提取可计数的文字。 */
    private final MarkdownProcessor markdownProcessor;

    /** 文章元数据与公开投影。 */
    private final ArticleMapper articleMapper;

    /** 详情正文。 */
    private final ArticleContentMapper articleContentMapper;

    /** 当前页的标签关联。 */
    private final ArticleTagMapper articleTagMapper;

    /** 数据库本地时间。 */
    private final Clock databaseClock;

    /**
     * 按首次发布时间的左闭右开区间和其余筛选条件分页。
     *
     * @param articleQueryDTO 已校验的分页与检索条件
     * @return 仅含公开字段的文章页，超出末页时记录为空
     */
    @Override
    @Transactional(readOnly = true)
    public IPage<ArticleVO> pagePublicArticles(ArticleQueryDTO articleQueryDTO) {
        // 1. 未来月份没有公开文章，直接返回空页，避免计算超出数据库范围的下月起点。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        Page<ArticleVO> page = new Page<>(articleQueryDTO.getPage(), articleQueryDTO.getPageSize());
        LocalDateTime monthStart = articleQueryDTO.getMonth() == null ? null
                : YearMonth.parse(articleQueryDTO.getMonth()).atDay(1).atStartOfDay();
        if (monthStart != null && monthStart.isAfter(now)) {
            return page;
        }

        // 2. 按时间范围查询以保留发布时间索引，关键词按字面包含匹配。
        String keyword = LikeUtil.escape(articleQueryDTO.getKeyword());
        page.setRecords(articleMapper.selectPublicArticles(page, articleQueryDTO, null,
                keyword == null ? null : "%" + keyword + "%", monthStart,
                monthStart == null ? null : monthStart.plusMonths(1), now));

        // 3. 按实际命中的文章批量补齐标签，不用多对多关联参与分页。
        fillPublicArticleTags(page.getRecords());
        return page;
    }

    /**
     * 在同一事务内增加阅读量并回读详情，后续组装失败时一并回滚。
     *
     * @param slug 文章别名
     * @param countView 实际阅读为真，HEAD 探测为假
     * @return 含本次阅读量的公开详情，目标不可见时返回 404
     */
    @Override
    @Transactional
    public PublicDetailVO getPublicArticle(String slug, boolean countView) {
        // 1. 用唯一别名和公开条件原子递增。显式保留修改时间，避免阅读影响后台编辑排序。
        LocalDateTime now = LocalDateTime.now(databaseClock);
        if (countView && articleMapper.incrementPublicArticleViewCount(slug, now) != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文章不存在");
        }

        // 2. 列表和详情共用公开投影，按后台保存规则处理空正文。
        List<ArticleVO> articles = articleMapper.selectPublicArticles(null, null, slug, null, null, null, now);
        if (articles.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文章不存在");
        }
        fillPublicArticleTags(articles);
        PublicDetailVO detail = BeanUtil.copyProperties(articles.getFirst(), PublicDetailVO.class);
        BlogArticleContent content = articleContentMapper.selectById(detail.getArticleId());
        detail.setMarkdownContent(content == null ? "" : content.getMarkdownContent());
        long wordCount = markdownProcessor.countArticleWords(detail.getMarkdownContent());
        detail.setWordCount(wordCount);
        detail.setReadingMinutes((int) Math.max(1, Math.ceilDiv(wordCount, 300)));

        // 3. 上下篇只按时间和 ID 定位，推荐不得通过隐藏分类暴露归属。
        detail.setPrevArticle(getAdjacentArticle(detail, now, true));
        detail.setNextArticle(getAdjacentArticle(detail, now, false));
        detail.setRelatedArticles(listRelatedArticles(detail, now));
        return detail;
    }

    /**
     * 为分类和标签统计固定同一个公开截止时间。
     *
     * @return 完整导航，包括公开文章数为零的展示项
     */
    @Override
    @Transactional(readOnly = true)
    public NavigationVO getArticleNavigation() {
        LocalDateTime now = LocalDateTime.now(databaseClock);
        return new NavigationVO(articleMapper.selectPublicCategories(now), articleMapper.selectPublicTags(now));
    }

    /**
     * 复用按文章分组的标签查询，仅映射三个公开字段。
     *
     * @param articles 通过公开条件筛选的文章，空页不查询
     */
    private void fillPublicArticleTags(List<ArticleVO> articles) {
        if (articles.isEmpty()) {
            return;
        }
        List<Long> articleIds = articles.stream().map(ArticleVO::getArticleId).toList();
        Map<Long, ArticleRowVO> tagsByArticleId = articleTagMapper.selectTagsByArticleIds(articleIds);
        for (ArticleVO article : articles) {
            ArticleRowVO row = tagsByArticleId.get(article.getArticleId());
            article.setTags(row == null ? List.of() : BeanUtil.copyToList(row.getTags(), PublicTagVO.class));
        }
    }

    /**
     * 按首次发布时间和 ID 联合定位，置顶不改变时间线。
     *
     * @param article 当前文章
     * @param now 公开截止时刻
     * @param previous 为真时向前查较早的一篇，否则查较晚的一篇
     * @return 相邻文章，不存在时为空
     */
    private ArticleLinkVO getAdjacentArticle(ArticleVO article, LocalDateTime now, boolean previous) {
        LambdaQueryWrapper<BlogArticle> query = ArticleVisibility.publicArticles(now)
                .select(BlogArticle::getArticleId, BlogArticle::getTitle, BlogArticle::getSlug)
                .and(range -> range
                        .lt(previous, BlogArticle::getPublishTime, article.getPublishTime())
                        .gt(!previous, BlogArticle::getPublishTime, article.getPublishTime())
                        .or(tie -> tie.eq(BlogArticle::getPublishTime, article.getPublishTime())
                                .lt(previous, BlogArticle::getArticleId, article.getArticleId())
                                .gt(!previous, BlogArticle::getArticleId, article.getArticleId())))
                .orderBy(true, !previous, BlogArticle::getPublishTime, BlogArticle::getArticleId);
        List<BlogArticle> articles = articleMapper.selectPage(new Page<>(1, 1, false), query).getRecords();
        return articles.isEmpty() ? null : BeanUtil.copyProperties(articles.getFirst(), ArticleLinkVO.class);
    }

    /**
     * 选取同一展示分类下最新的其他公开文章。
     *
     * @param article 当前文章
     * @param now 公开截止时刻
     * @return 至多六篇推荐，无展示分类时为空列表
     */
    private List<ArticleLinkVO> listRelatedArticles(ArticleVO article, LocalDateTime now) {
        if (article.getCategory() == null) {
            return List.of();
        }
        LambdaQueryWrapper<BlogArticle> query = ArticleVisibility.publicArticles(now)
                .select(BlogArticle::getArticleId, BlogArticle::getTitle, BlogArticle::getSlug)
                .eq(BlogArticle::getCategoryId, article.getCategory().getCategoryId())
                .ne(BlogArticle::getArticleId, article.getArticleId())
                .orderByDesc(BlogArticle::getPublishTime, BlogArticle::getArticleId);
        return articleMapper.selectPage(new Page<>(1, 6, false), query)
                .convert(related -> BeanUtil.copyProperties(related, ArticleLinkVO.class))
                .getRecords();
    }
}
