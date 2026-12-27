package com.xuan.service.article;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.article.TagDTO;
import com.xuan.dto.article.TagPageQueryDTO;
import com.xuan.entity.article.BlogTag;

import java.util.List;

/**
 * 标签服务接口。
 */
public interface ITagService extends IService<BlogTag> {

    /**
     * 分页查询后台标签。
     *
     * @param queryDTO 标签分页查询参数
     * @return 标签分页结果
     */
    Page<BlogTag> pageTags(TagPageQueryDTO queryDTO);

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
     * 修改标签。
     *
     * @param tagId 标签 ID
     * @param tagDTO 标签资料
     * @return 修改后的标签
     */
    BlogTag updateTag(Long tagId, TagDTO tagDTO);

    /**
     * 批量删除标签。
     *
     * @param ids 标签 ID 列表
     */
    void batchDeleteTags(List<Long> ids);
}
