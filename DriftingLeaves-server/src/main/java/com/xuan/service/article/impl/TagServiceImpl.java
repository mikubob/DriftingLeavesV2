package com.xuan.service.article.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.constant.CacheNames;
import com.xuan.dto.KeywordPageQueryDTO;
import com.xuan.dto.TagDTO;
import com.xuan.entity.article.BlogArticleTag;
import com.xuan.entity.article.BlogTag;
import com.xuan.mapper.article.ArticleTagMapper;
import com.xuan.mapper.article.TagMapper;
import com.xuan.service.article.ITagService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.article.TagVO;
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
@CacheConfig(cacheNames = CacheNames.ARTICLE_TAGS)
@RequiredArgsConstructor
public class TagServiceImpl implements ITagService {

    private final TagMapper tagMapper;
    private final ArticleTagMapper articleTagMapper;

    @Override
    @Cacheable(key = "'page:' + #keywordPageQueryDTO.page + ':' + #keywordPageQueryDTO.pageSize + ':'"
            + " + (#keywordPageQueryDTO.keyword == null ? '' : #keywordPageQueryDTO.keyword)")
    public IPage<TagVO> pageTags(KeywordPageQueryDTO keywordPageQueryDTO) {
        // 1. 按标签名称做字面包含匹配，% 和 _ 均按普通字符处理。
        String keyword = LikeUtil.escape(keywordPageQueryDTO.getKeyword());

        // 2. 由 MyBatis-Plus 分页插件按相同条件统计总数并查询当前页。
        Page<BlogTag> page = new Page<>(keywordPageQueryDTO.getPage(), keywordPageQueryDTO.getPageSize());
        return tagMapper.selectPage(page, new LambdaQueryWrapper<BlogTag>()
                .like(keyword != null, BlogTag::getTagName, keyword)
                .orderByAsc(BlogTag::getTagId))
                .convert(this::toTagVO);
    }

    /**
     * 查询标签详情。
     *
     * @param tagId 标签 ID
     * @return 标签详情
     */
    @Override
    @Cacheable(key = "'detail:' + #tagId")
    public TagVO getTagById(Long tagId) {
        BlogTag tag = tagMapper.selectById(tagId);
        if (tag == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
        return toTagVO(tag);
    }

    @Override
    @EvictTagCaches
    public TagVO addTag(TagDTO tagDTO) {
        BlogTag tag = BeanUtil.copyProperties(tagDTO, BlogTag.class);

        tagMapper.insert(tag);
        return toTagVO(tag);
    }

    @Override
    @Transactional
    @EvictTagCaches
    public TagVO updateTag(Long tagId, TagDTO tagDTO) {
        // 1. 仅更新标签资料，保留创建时间和文章关联。
        BlogTag tag = BeanUtil.copyProperties(tagDTO, BlogTag.class);
        tag.setTagId(tagId);
        tagMapper.updateById(tag);

        // 2. 查询修改后的标签，返回自动填充的更新时间。
        return getTagById(tagId);
    }

    @Override
    @Transactional
    @EvictTagCaches
    public void batchDeleteTags(List<Long> tagIds) {
        // 1. 先核齐标签，避免无效请求改动文章关联。
        IdUtil.requireIds(tagIds);
        if (tagMapper.selectCount(new LambdaQueryWrapper<BlogTag>()
                .in(BlogTag::getTagId, tagIds)) != tagIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }

        // 2. 删除文章与所选标签的关联，保留文章。
        articleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>()
                .in(BlogArticleTag::getTagId, tagIds));

        // 3. 目标不完整时，删除和文章关联变更一起回滚。
        if (tagMapper.deleteByIds(tagIds) != tagIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "标签不存在");
        }
    }

    /**
     * 分页、详情和写入响应共用标签字段映射。
     *
     * @param tag 已读取或插入的标签
     * @return 对外展示的标签资料
     */
    private TagVO toTagVO(BlogTag tag) {
        return BeanUtil.copyProperties(tag, TagVO.class);
    }

    /**
     * 标签变更只清理标签和报表，不影响文章列表。
     */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @CacheEvict(cacheNames = {CacheNames.ARTICLE_TAGS, CacheNames.BLOG_REPORT}, allEntries = true)
    private @interface EvictTagCaches {
    }
}
