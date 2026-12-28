package com.xuan.service.article;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.article.TagDTO;
import com.xuan.dto.article.TagPageQueryDTO;
import com.xuan.entity.article.BlogTag;

import java.util.List;

/**
 * 标签服务接口。
 */
public interface ITagService {

    /**
     * 分页查询后台标签。
     *
     * @param tagPageQueryDTO 标签分页查询参数
     * @return 标签分页结果
     */
    Page<BlogTag> pageTags(TagPageQueryDTO tagPageQueryDTO);

    /**
     * 查询标签详情。
     *
     * @param tagId 标签 ID
     * @return 标签详情
     */
    BlogTag getTagById(Long tagId);

    /**
     * 新增标签。
     *
     * @param tagDTO 新增标签参数
     * @return 新增的标签
     */
    BlogTag addTag(TagDTO tagDTO);

    /**
     * 修改标签名称和别名，保留与文章的关联。
     *
     * @param tagId 标签 ID
     * @param tagDTO 标签资料
     * @return 修改后的标签
     */
    BlogTag updateTag(Long tagId, TagDTO tagDTO);

    /**
     * 批量删除标签并解除文章关联，保留文章。任一标签缺失时整批回滚。
     *
     * @param tagIds 标签 ID 列表
     */
    void batchDeleteTags(List<Long> tagIds);
}
