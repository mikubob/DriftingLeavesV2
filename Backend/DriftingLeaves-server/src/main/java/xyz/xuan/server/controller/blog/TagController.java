package xyz.xuan.server.controller.blog;

import xyz.xuan.server.service.TagService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标签导航接口
 */
@RestController("blogTagController")
@RequestMapping("/blog/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;
}
