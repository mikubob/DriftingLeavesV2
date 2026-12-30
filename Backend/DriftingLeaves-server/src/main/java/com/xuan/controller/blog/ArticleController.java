package com.xuan.controller.blog;

import com.xuan.service.ArticleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 博客文章接口
 */
@RestController("blogArticleController")
@RequestMapping("/blog/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleService articleService;
}
