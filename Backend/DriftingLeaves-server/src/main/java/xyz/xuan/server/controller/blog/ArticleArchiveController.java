package xyz.xuan.server.controller.blog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.blog.ArticleArchiveQueryDTO;
import xyz.xuan.pojo.vo.blog.ArticleArchiveVO;
import xyz.xuan.server.service.ArticleReadService;

/**
 * 文章归档接口
 */
@RestController
@RequestMapping("/blog/archives")
@RequiredArgsConstructor
public class ArticleArchiveController {

    private final ArticleReadService articleReadService;

    /**
     * 按首次发布月份查询可读文章
     *
     * @param articleArchiveQueryDTO 月份和分页条件
     * @return 文章归档
     */
    @GetMapping
    public ResponseResult<PageResult<ArticleArchiveVO>> getArchivePage(
            @Valid ArticleArchiveQueryDTO articleArchiveQueryDTO) {
        return ResponseResult.ok(articleReadService.getArchivePage(articleArchiveQueryDTO));
    }
}
