package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分类导航接口
 */
@RestController("blogCategoryController")
@RequestMapping("/blog/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;
}
