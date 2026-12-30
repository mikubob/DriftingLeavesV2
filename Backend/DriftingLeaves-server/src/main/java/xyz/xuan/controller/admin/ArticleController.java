package xyz.xuan.controller.admin;

import xyz.xuan.service.ArticleService;
import xyz.xuan.service.FileRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文章管理接口
 */
@RestController("adminArticleController")
@RequestMapping("/admin/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleService articleService;
    private final FileRecordService fileRecordService;
}
