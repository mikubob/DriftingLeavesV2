package com.xuan.controller.Admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.result.Result;
import com.xuan.service.ITagService;
import com.xuan.vo.AdminTagVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端标签相关接口controller
 */
@RestController
@RequestMapping("/admin/tags")
@RequiredArgsConstructor
public class AdminTagController {

    private final ITagService tagService;

    /**
     * 查询全部标签
     *
     * @return 标签列表
     */
    @GetMapping
    @SaCheckPermission("blog:tag:query")
    public Result<List<AdminTagVO>> listTags() {
        return Result.ok(tagService.listTags());
    }
}
