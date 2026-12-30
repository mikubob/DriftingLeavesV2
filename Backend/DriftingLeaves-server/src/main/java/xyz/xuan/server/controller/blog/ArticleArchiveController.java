package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.ArticleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文章归档接口
 */
@RestController
@RequestMapping("/blog/archives")
@RequiredArgsConstructor
public class ArticleArchiveController {

    private final ArticleService articleService;
}
