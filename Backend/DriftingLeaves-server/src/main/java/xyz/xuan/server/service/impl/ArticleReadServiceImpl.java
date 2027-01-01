package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.convert.Convert;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.FileUtils;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.dto.blog.ArticleArchiveQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleReader;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.enums.SiteEnum;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.blog.ArticleArchiveVO;
import xyz.xuan.pojo.vo.blog.ArticleCardVO;
import xyz.xuan.pojo.vo.blog.ArticleDetailVO;
import xyz.xuan.pojo.vo.blog.ArticleLinkVO;
import xyz.xuan.pojo.vo.blog.ArticleNavigationVO;
import xyz.xuan.server.mapper.ArticleReadMapper;
import xyz.xuan.server.service.ArticleReadService;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.PermissionService;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * 按读者身份限定文章阅读范围，组装阅读资料并记录访问
 */
@Service
@RequiredArgsConstructor
public class ArticleReadServiceImpl implements ArticleReadService {

    private final ArticleReadMapper articleReadMapper;
    private final PermissionService permissionService;
    private final FileRecordService fileRecordService;
    private final PageViewService pageViewService;

    /**
     * 从博客会话获取当前读者
     *
     * @return 本次请求的阅读范围
     */
    private ArticleReader getCurrentReader() {
        return getReader(Convert.toLong(StpUtil.getLoginIdDefaultNull()));
    }

    /**
     * 阅读他人私密稿须同时具备后台入口和全站详情权限
     *
     * @param userId 读者 ID，匿名时为空
     * @return 当前有效授权对应的阅读范围
     */
    private ArticleReader getReader(Long userId) {
        if (userId == null) {
            return new ArticleReader(null, false);
        }
        List<String> permissions = permissionService.getPermissionKeysByUserId(userId);
        boolean canReadPrivate = permissions.contains(AuthConstants.ADMIN_ACCESS)
                && permissions.contains(AuthConstants.ARTICLE_DETAILS);
        return new ArticleReader(userId, canReadPrivate);
    }

    /**
     * 按当前页批量补充标签、点赞和图片，不加载正文
     *
     * @param articleQueryDTO 分页和筛选条件
     * @return 文章卡片分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public PageResult<ArticleCardVO> getArticlePage(ArticleQueryDTO articleQueryDTO) {
        ArticleReader reader = getCurrentReader();
        Page<ArticleCardVO> page = new Page<>(articleQueryDTO.getPageNum(), articleQueryDTO.getPageSize());
        Page<ArticleCardVO> articles = articleReadMapper.selectArticlePage(page, articleQueryDTO, reader);
        fillArticleCards(articles.getRecords(), reader.getUserId());
        return PageResult.from(articles);
    }

    /**
     * 先按阅读权限累加阅读量，再读取本次计数和正文。访问或详情处理失败时一起回滚
     *
     * @param slug         文章别名
     * @param visitorKey   浏览器 UUID
     * @param referrerHost 来源主机名
     * @return 文章详情及相关链接
     * @throws BusinessException 文章不可读或访问记录写入失败
     */
    @Override
    @Transactional
    public ArticleDetailVO readArticle(String slug, String visitorKey, String referrerHost) {
        ArticleReader reader = getCurrentReader();
        int updated = articleReadMapper.incrementVisitCount(slug, reader);
        if (updated != 1) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
        ArticleDetailVO article = articleReadMapper.selectArticleDetail(slug, reader);
        if (article == null) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }

        PageViewDTO pageViewDTO = new PageViewDTO();
        pageViewDTO.setSite(SiteEnum.BLOG);
        pageViewDTO.setVisitorKey(visitorKey);
        pageViewDTO.setPagePath("/articles/" + slug);
        pageViewDTO.setReferrerHost(referrerHost);
        pageViewService.recordPageView(pageViewDTO, article.getId());

        fillArticleCards(List.of(article), reader.getUserId());
        article.setContentHtml(resolveContentImages(article.getContentHtml()));
        ArticleLinkVO previous = articleReadMapper.selectAdjacentArticle(article, reader, true);
        ArticleLinkVO next = articleReadMapper.selectAdjacentArticle(article, reader, false);
        List<ArticleLinkVO> related = articleReadMapper.selectRelatedArticles(article, reader);
        article.setPrevious(previous);
        article.setNext(next);
        article.setRelated(related);
        return article;
    }

    /**
     * 按文章 ID 合并可见标签和点赞信息，封面与头像统一替换为临时地址
     *
     * @param articles 文章卡片
     * @param userId   博客用户 ID，匿名时为空
     */
    private void fillArticleCards(List<ArticleCardVO> articles, Long userId) {
        if (articles.isEmpty()) {
            return;
        }
        List<Long> articleIds = articles.stream().map(ArticleCardVO::getId).toList();
        Map<Long, ArticleCardVO> associations = articleReadMapper.selectArticleAssociations(articleIds, userId);
        List<String> imageKeys = articles.stream()
                .flatMap(article -> Stream.of(article.getCover(), article.getAuthorAvatar()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, String> imageUrls = fileRecordService.getImageUrls(imageKeys);
        for (ArticleCardVO article : articles) {
            ArticleCardVO association = associations.get(article.getId());
            article.setTags(association.getTags());
            article.setLiked(association.getLiked());
            article.setLikeCount(association.getLikeCount());
            if (article.getCover() != null) {
                article.setCover(imageUrls.get(article.getCover()));
            }
            if (article.getAuthorAvatar() != null) {
                article.setAuthorAvatar(imageUrls.get(article.getAuthorAvatar()));
            }
        }
    }

    /**
     * 正文只签发已登记的文章插图，外部图片保留原地址，已删除的插图保留替代文字
     *
     * @param contentHtml 过滤后的正文
     * @return 包含当前图片地址的 HTML
     */
    private String resolveContentImages(String contentHtml) {
        if (!contentHtml.contains("<img")) {
            return contentHtml;
        }
        Document document = Jsoup.parseBodyFragment(contentHtml);
        document.outputSettings().prettyPrint(false);
        List<Element> images = document.select("img[src]").stream()
                .filter(image -> FileUtils.isValidObjectKey(image.attr("src")))
                .toList();
        List<String> keys = images.stream()
                .map(image -> image.attr("src"))
                .filter(key -> key.startsWith(UploadEnum.ARTICLE_CONTENT.getDirectory() + "/"))
                .distinct()
                .toList();
        Map<String, String> urls = fileRecordService.getImageUrls(keys);
        for (Element image : images) {
            String url = urls.get(image.attr("src"));
            if (url == null) {
                image.removeAttr("src");
            } else {
                image.attr("src", url);
            }
        }
        return document.body().html();
    }

    /**
     * 按当前阅读范围统计可见分类
     *
     * @return 分类导航
     */
    @Override
    public List<ArticleNavigationVO> getCategoryNavigation() {
        ArticleReader reader = getCurrentReader();
        return articleReadMapper.selectCategoryNavigation(reader);
    }

    /**
     * 按当前阅读范围统计可见标签
     *
     * @return 标签导航
     */
    @Override
    public List<ArticleNavigationVO> getTagNavigation() {
        ArticleReader reader = getCurrentReader();
        return articleReadMapper.selectTagNavigation(reader);
    }

    /**
     * 按北京时间计算归档月份的起止秒，未指定月份时返回全部可读文章
     *
     * @param articleArchiveQueryDTO 月份和分页条件
     * @return 按首次发布时间倒序的归档
     */
    @Override
    public PageResult<ArticleArchiveVO> getArchivePage(ArticleArchiveQueryDTO articleArchiveQueryDTO) {
        LocalDateTime start = null;
        LocalDateTime end = null;
        if (articleArchiveQueryDTO.getMonth() != null) {
            YearMonth month = YearMonth.parse(articleArchiveQueryDTO.getMonth());
            start = month.atDay(1).atStartOfDay();
            end = month.atEndOfMonth().atTime(23, 59, 59);
        }
        ArticleReader reader = getCurrentReader();
        Page<ArticleArchiveVO> page = new Page<>(articleArchiveQueryDTO.getPageNum(),
                articleArchiveQueryDTO.getPageSize());
        Page<ArticleArchiveVO> archives = articleReadMapper.selectArchivePage(page, reader, start, end);
        return PageResult.from(archives);
    }

    /**
     * 互动不计阅读量，不区分文章缺失和无权查看
     *
     * @param articleId 文章 ID
     * @throws BusinessException 未找到可读文章
     */
    @Override
    public void checkArticleReadable(Long articleId) {
        Article article = getReadableArticle(articleId, Convert.toLong(StpUtil.getLoginIdDefaultNull()));
        if (article == null) {
            throw new BusinessException(404, MessageConstants.ARTICLE_NOT_FOUND);
        }
    }

    /**
     * 按指定读者的当前授权查询文章，供两端发言和回复通知复核使用
     *
     * @param articleId 文章 ID
     * @param userId    读者 ID，匿名时为空
     * @return 可读文章的基本资料，不可读时为空
     */
    @Override
    public Article getReadableArticle(Long articleId, Long userId) {
        ArticleReader reader = getReader(userId);
        return articleReadMapper.selectReadableArticle(articleId, reader);
    }
}
