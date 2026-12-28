package com.xuan.service.article.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.article.TagDTO;
import com.xuan.dto.article.TagPageQueryDTO;
import com.xuan.entity.article.BlogArticleTag;
import com.xuan.entity.article.BlogTag;
import com.xuan.mapper.article.ArticleTagMapper;
import com.xuan.mapper.article.TagMapper;
import com.xuan.service.article.ITagService;
import com.xuan.utils.LikeUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 标签服务实现类。
 */
@Service
@RequiredArgsConstructor
public class TagServiceImpl extends ServiceImpl<TagMapper, BlogTag> implements ITagService {

    private final ArticleTagMapper articleTagMapper;

    /**
     * 分页查询后台标签。
     *
     * @param queryDTO 标签分页查询参数
     * @return 标签分页结果
     */
    @Override
    @Cacheable(value = "articleTags",
            key = "'page:' + #queryDTO.page + ':' + #queryDTO.pageSize + ':' + (#queryDTO.keyword == null ? '' : #queryDTO.keyword)")
    public Page<BlogTag> pageTags(TagPageQueryDTO queryDTO) {
        // 1. 按标签名称做字面包含匹配，% 和 _ 均按普通字符处理。
        String keyword = LikeUtils.escape(queryDTO.getKeyword());

        // 2. 由 MyBatis-Plus 分页插件按相同条件统计总数并查询当前页。
        Page<BlogTag> page = new Page<>(queryDTO.getPage(), queryDTO.getPageSize());
        return page(page, new LambdaQueryWrapper<BlogTag>()
                .like(keyword != null, BlogTag::getTagName, keyword)
                .orderByAsc(BlogTag::getTagId));
    }

    /**
     * 查询标签详情。
     *
     * @param tagId 标签 ID
     * @return 标签详情
     */
    @Override
    @Cacheable(value = "articleTags", key = "'detail:' + #tagId")
    public BlogTag getTagById(Long tagId) {
        BlogTag tag = getById(tagId);
        if (tag == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
        return tag;
    }

    /**
     * 新增标签。
     *
     * @param tagDTO 新增标签参数
     * @return 新增的标签
     */
    @Override
    @Caching(evict = {
            @CacheEvict(value = "articleTags", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public BlogTag addTag(TagDTO tagDTO) {
        // 1. 将新增参数转换为标签实体。
        BlogTag tag = BlogTag.builder()
                .tagName(tagDTO.getTagName())
                .slug(tagDTO.getSlug())
                .build();

        // 2. 保存标签并返回包含主键和时间的记录。
        save(tag);
        return tag;
    }

    /**
     * 修改标签。
     *
     * @param tagId 标签 ID
     * @param tagDTO 标签资料
     * @return 修改后的标签
     */
    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "articleTags", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public BlogTag updateTag(Long tagId, TagDTO tagDTO) {
        // 1. 仅更新标签资料，保留创建时间和文章关联。
        updateById(BlogTag.builder()
                .tagId(tagId)
                .tagName(tagDTO.getTagName())
                .slug(tagDTO.getSlug())
                .build());

        // 2. 查询修改后的标签，返回自动填充的更新时间。
        return getTagById(tagId);
    }

    /**
     * 批量删除标签。
     *
     * @param ids 标签 ID 列表
     */
    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "articleTags", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public void batchDeleteTags(List<Long> ids) {
        // 1. 检查所选标签是否全部存在。
        checkTagIds(ids);

        // 2. 删除文章与所选标签的关联，保留文章。
        articleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>().in(BlogArticleTag::getTagId, ids));

        // 3. 批量删除标签。
        removeByIds(ids);
    }

    /**
     * 检查并锁定所选标签。
     *
     * @param ids 标签 ID 列表
     */
    private void checkTagIds(List<Long> ids) {
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        List<Long> lockedIds = baseMapper.selectObjs(new LambdaQueryWrapper<BlogTag>()
                .select(BlogTag::getTagId)
                .in(BlogTag::getTagId, ids)
                .orderByAsc(BlogTag::getTagId)
                .last("FOR UPDATE"));
        if (lockedIds.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
    }
}
