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
 * 分类导航接口
 */
@RestController("blogCategoryController")
@RequestMapping("/blog/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final ArticleReadService articleReadService;

    /**
     * 查询可见分类和当前读者可读的文章数
     *
     * @return 分类导航
     */
    @GetMapping
    public ResponseResult<List<ArticleNavigationVO>> getCategoryNavigation() {
        return ResponseResult.ok(articleReadService.getCategoryNavigation());
    }
}
