package com.xuan.service.article.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.config.RedisConfig;
import com.xuan.dto.article.TagDTO;
import com.xuan.dto.article.TagPageQueryDTO;
import com.xuan.entity.article.BlogArticleTag;
import com.xuan.entity.article.BlogTag;
import com.xuan.mapper.article.ArticleTagMapper;
import com.xuan.mapper.article.TagMapper;
import com.xuan.service.article.ITagService;
import com.xuan.utils.LikeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

/**
 * 标签服务实现类。
 */
@Service
@CacheConfig(cacheNames = RedisConfig.ARTICLE_TAGS)
@RequiredArgsConstructor
public class TagServiceImpl implements ITagService {

    private final TagMapper tagMapper;
    private final ArticleTagMapper articleTagMapper;

    /**
     * 分页查询后台标签。
     *
     * @param tagPageQueryDTO 标签分页查询参数
     * @return 标签分页结果
     */
    @Override
    @Cacheable(key = "'page:' + #tagPageQueryDTO.page + ':' + #tagPageQueryDTO.pageSize + ':'"
            + " + (#tagPageQueryDTO.keyword == null ? '' : #tagPageQueryDTO.keyword)")
    public Page<BlogTag> pageTags(TagPageQueryDTO tagPageQueryDTO) {
        // 1. 按标签名称做字面包含匹配，% 和 _ 均按普通字符处理。
        String keyword = LikeUtil.escape(tagPageQueryDTO.getKeyword());

        // 2. 由 MyBatis-Plus 分页插件按相同条件统计总数并查询当前页。
        Page<BlogTag> page = new Page<>(tagPageQueryDTO.getPage(), tagPageQueryDTO.getPageSize());
        return tagMapper.selectPage(page, new LambdaQueryWrapper<BlogTag>()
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
    @Cacheable(key = "'detail:' + #tagId")
    public BlogTag getTagById(Long tagId) {
        BlogTag tag = tagMapper.selectById(tagId);
        if (tag == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
        return tag;
    }

    /**
     * 新增标签，保存文章时再关联标签。
     *
     * @param tagDTO 新增标签参数
     * @return 包含生成的主键和时间字段的标签
     */
    @Override
    @EvictTagCaches
    public BlogTag addTag(TagDTO tagDTO) {
        BlogTag tag = BlogTag.builder()
                .tagName(tagDTO.getTagName())
                .slug(tagDTO.getSlug())
                .build();

        tagMapper.insert(tag);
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
    @EvictTagCaches
    public BlogTag updateTag(Long tagId, TagDTO tagDTO) {
        // 1. 仅更新标签资料，保留创建时间和文章关联。
        tagMapper.updateById(BlogTag.builder()
                .tagId(tagId)
                .tagName(tagDTO.getTagName())
                .slug(tagDTO.getSlug())
                .build());

        // 2. 查询修改后的标签，返回自动填充的更新时间。
        return getTagById(tagId);
    }

    /**
     * 先解除所选标签的文章关联，再按实际删除数量核齐整批。
     *
     * @param tagIds 标签 ID 列表
     */
    @Override
    @Transactional
    @EvictTagCaches
    public void batchDeleteTags(List<Long> tagIds) {
        // 1. 检查所选标签是否全部存在。
        checkTagIds(tagIds);

        // 2. 删除文章与所选标签的关联，保留文章。
        articleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>()
                .in(BlogArticleTag::getTagId, tagIds));

        // 3. 核对后若有标签被其他请求删除，本次删除和文章关联变更一起回滚。
        if (tagMapper.deleteByIds(tagIds) != tagIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
    }

    /**
     * 核对所选标签。
     *
     * @param tagIds 标签 ID 列表
     */
    private void checkTagIds(List<Long> tagIds) {
        if (tagIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (tagMapper.selectCount(new LambdaQueryWrapper<BlogTag>()
                .in(BlogTag::getTagId, tagIds)) != tagIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
    }

    /**
     * 标签变更只清理标签和报表，不影响文章列表。
     */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @CacheEvict(cacheNames = {RedisConfig.ARTICLE_TAGS, RedisConfig.BLOG_REPORT}, allEntries = true)
    private @interface EvictTagCaches {
    }
}
