package xyz.xuan.server.controller.blog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.dto.blog.ArticleQueryDTO;
import xyz.xuan.pojo.entity.Visitor;
import xyz.xuan.pojo.vo.blog.ArticleCardVO;
import xyz.xuan.pojo.vo.blog.ArticleDetailVO;
import xyz.xuan.server.service.ArticleReadService;

/**
 * 博客文章接口
 */
@RestController("blogArticleController")
@RequestMapping("/blog/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleReadService articleReadService;

    /**
     * 分页查询或搜索可读文章
     *
     * @param articleQueryDTO 分页和筛选条件
     * @return 文章列表
     */
    @GetMapping
    public ResponseResult<PageResult<ArticleCardVO>> getArticlePage(@Valid ArticleQueryDTO articleQueryDTO) {
        return ResponseResult.ok(articleReadService.getArticlePage(articleQueryDTO));
    }

    /**
     * 按别名阅读文章，每次成功请求记录一次访问
     *
     * @param slug         文章别名
     * @param visitorKey   浏览器 UUID
     * @param referrerHost 来源主机名
     * @return 文章详情
     */
    @GetMapping("/{slug}")
    public ResponseResult<ArticleDetailVO> readArticle(
            @PathVariable @Size(max = 191) @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*") String slug,
            @RequestHeader("X-Visitor-Key") @Pattern(regexp = Visitor.VISITOR_KEY_PATTERN) String visitorKey,
            @RequestHeader(value = "X-Referrer-Host", required = false)
            @Size(max = 253) @Pattern(regexp = PageViewDTO.REFERRER_HOST_PATTERN) String referrerHost) {
        return ResponseResult.ok(articleReadService.readArticle(slug, visitorKey, referrerHost));
    }
}
