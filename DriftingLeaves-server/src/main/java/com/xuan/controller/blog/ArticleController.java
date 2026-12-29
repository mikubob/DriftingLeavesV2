package com.xuan.controller.blog;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.article.ArticleQueryDTO;
import com.xuan.result.Result;
import com.xuan.service.article.IArticleReadService;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
import com.xuan.vo.article.PublicDetailVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 博客公开文章检索、阅读和导航入口。
 */
@Slf4j
@RestController
@RequestMapping("/blog")
@RequiredArgsConstructor
public class ArticleController {

    /** 公开阅读服务。 */
    private final IArticleReadService articleReadService;

    /**
     * 分页检索公开文章。
     *
     * @param articleQueryDTO 分页和检索条件
     * @return 按置顶、首次发布时间和 ID 降序排列的文章页
     */
    @GetMapping("/articles")
    public Result<IPage<ArticleVO>> pagePublicArticles(@Valid @ModelAttribute ArticleQueryDTO articleQueryDTO) {
        log.debug("检索公开文章，页码={}，每页条数={}", articleQueryDTO.getPage(), articleQueryDTO.getPageSize());
        return Result.ok(articleReadService.pagePublicArticles(articleQueryDTO));
    }

    /**
     * 按别名读取公开文章，HEAD 探测不累计阅读量。
     *
     * @param slug 区分大小写的文章别名
     * @param method 实际请求方法
     * @return 文章详情，不可见时返回 404
     */
    @GetMapping(value = "/articles/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<PublicDetailVO> getPublicArticle(
            @PathVariable @Size(max = 200) @Pattern(regexp = "[a-zA-Z0-9]+(?:-[a-zA-Z0-9]+)*") String slug,
            HttpMethod method) {
        log.debug("读取公开文章，别名={}", slug);
        return Result.ok(articleReadService.getPublicArticle(slug, HttpMethod.GET.equals(method)));
    }

    /**
     * 读取完整公开导航。
     *
     * @return 带公开文章数的展示分类和标签
     */
    @GetMapping("/navigation")
    public Result<NavigationVO> getArticleNavigation() {
        log.debug("查询公开文章导航");
        return Result.ok(articleReadService.getArticleNavigation());
    }
}
