package xyz.xuan.server.controller.blog;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.blog.ArticleNavigationVO;
import xyz.xuan.server.service.ArticleReadService;

import java.util.List;

/**
 * 标签导航接口
 */
@RestController("blogTagController")
@RequestMapping("/blog/tags")
@RequiredArgsConstructor
public class TagController {

    private final ArticleReadService articleReadService;

    /**
     * 查询可见标签和当前读者可读的文章数
     *
     * @return 标签导航
     */
    @GetMapping
    public ResponseResult<List<ArticleNavigationVO>> getTagNavigation() {
        return ResponseResult.ok(articleReadService.getTagNavigation());
    }
}
