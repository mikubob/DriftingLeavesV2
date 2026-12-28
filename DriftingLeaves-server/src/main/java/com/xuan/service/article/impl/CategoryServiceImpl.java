package com.xuan.service.article.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.article.CategoryAddDTO;
import com.xuan.dto.article.CategoryDTO;
import com.xuan.dto.article.CategoryPageQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.article.BlogCategory;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.article.CategoryMapper;
import com.xuan.service.article.ICategoryService;
import com.xuan.utils.LikeUtils;
import com.xuan.vo.article.CategorySortVO;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * 分类服务实现类。
 */
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, BlogCategory> implements ICategoryService {

    private final ArticleMapper articleMapper;

    /**
     * 分页查询后台分类。
     *
     * @param queryDTO 分类分页查询参数
     * @return 分类分页结果
     */
    @Override
    @Cacheable(value = "articleCategories",
            key = "'page:' + #queryDTO.page + ':' + #queryDTO.pageSize + ':' + (#queryDTO.keyword == null ? '' : #queryDTO.keyword) + ':' + (#queryDTO.status == null ? '' : #queryDTO.status)")
    public Page<BlogCategory> pageCategories(CategoryPageQueryDTO queryDTO) {
        // 1. 按分类名称做字面包含匹配，% 和 _ 均按普通字符处理。
        String keyword = LikeUtils.escape(queryDTO.getKeyword());

        // 2. 由 MyBatis-Plus 分页插件按相同条件统计总数并查询当前页。
        Page<BlogCategory> page = new Page<>(queryDTO.getPage(), queryDTO.getPageSize());
        return page(page, new LambdaQueryWrapper<BlogCategory>()
                .like(keyword != null, BlogCategory::getCategoryName, keyword)
                .eq(queryDTO.getStatus() != null, BlogCategory::getStatus, queryDTO.getStatus())
                .orderByAsc(BlogCategory::getSortOrder, BlogCategory::getCategoryId));
    }

    /**
     * 查询分类详情。
     *
     * @param categoryId 分类 ID
     * @return 分类详情
     */
    @Override
    @Cacheable(value = "articleCategories", key = "'detail:' + #categoryId")
    public BlogCategory getCategoryById(Long categoryId) {
        BlogCategory category = getById(categoryId);
        if (category == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分类不存在");
        }
        return category;
    }

    /**
     * 新增分类。
     *
     * @param categoryAddDTO 新增分类参数
     * @return 新增的分类
     */
    @Override
    @Caching(evict = {
            @CacheEvict(value = "articleCategories", allEntries = true),
            @CacheEvict(value = "articleList", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public BlogCategory addCategory(CategoryAddDTO categoryAddDTO) {
        // 1. 将新增参数转换为分类实体。
        BlogCategory category = BlogCategory.builder()
                .categoryName(categoryAddDTO.getCategoryName())
                .slug(categoryAddDTO.getSlug())
                .description(categoryAddDTO.getDescription())
                .sortOrder(categoryAddDTO.getSortOrder())
                .status(categoryAddDTO.getStatus())
                .build();

        // 2. 保存分类并返回包含主键和时间的记录。
        save(category);
        return category;
    }

    /**
     * 修改分类。
     *
     * @param categoryId 分类 ID
     * @param categoryDTO 分类资料
     * @return 修改后的分类
     */
    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "articleCategories", allEntries = true),
            @CacheEvict(value = "articleList", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public BlogCategory updateCategory(Long categoryId, CategoryDTO categoryDTO) {
        // 1. 显式设置 description，允许传 null 清空介绍，保留展示状态和文章关联。
        baseMapper.update(new LambdaUpdateWrapper<BlogCategory>()
                .eq(BlogCategory::getCategoryId, categoryId)
                .set(BlogCategory::getCategoryName, categoryDTO.getCategoryName())
                .set(BlogCategory::getSlug, categoryDTO.getSlug())
                .set(BlogCategory::getDescription, categoryDTO.getDescription())
                .set(BlogCategory::getSortOrder, categoryDTO.getSortOrder()));

        // 2. 查询修改后的分类，返回数据库维护的更新时间。
        return getCategoryById(categoryId);
    }

    /**
     * 批量删除分类。
     *
     * @param ids 分类 ID 列表
     */
    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "articleCategories", allEntries = true),
            @CacheEvict(value = "articleList", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public void batchDeleteCategories(List<Long> ids) {
        // 1. 检查所选分类是否全部存在。
        checkCategoryIds(ids);

        // 2. 清空文章的分类 ID，保留文章。
        articleMapper.update(new LambdaUpdateWrapper<BlogArticle>()
                .in(BlogArticle::getCategoryId, ids)
                .set(BlogArticle::getCategoryId, null));

        // 3. 批量删除分类。
        removeByIds(ids);
    }

    /**
     * 批量修改分类状态。
     *
     * @param ids 分类 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "articleCategories", allEntries = true),
            @CacheEvict(value = "articleList", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public void batchUpdateStatus(List<Long> ids, Integer status) {
        // 1. 检查所选分类是否全部存在。
        checkCategoryIds(ids);

        // 2. 仅修改状态发生变化的分类。
        baseMapper.update(new LambdaUpdateWrapper<BlogCategory>()
                .in(BlogCategory::getCategoryId, ids)
                .ne(BlogCategory::getStatus, status)
                .set(BlogCategory::getStatus, status));
    }

    /**
     * 查询后台分类排序。
     *
     * @return 包含隐藏分类的完整排序列表
     */
    @Override
    @Cacheable(value = "articleCategories", key = "'sortOrder'")
    public List<CategorySortVO> listCategorySortOrder() {
        // 1. 隐藏分类也参与排序。排序值相同时按 ID 排列，与提交时的校验顺序一致。
        List<BlogCategory> categories = list(new LambdaQueryWrapper<BlogCategory>()
                .select(BlogCategory::getCategoryId, BlogCategory::getCategoryName, BlogCategory::getSortOrder)
                .orderByAsc(BlogCategory::getSortOrder, BlogCategory::getCategoryId));

        // 2. 用 ArrayList 保存排序项，确保 Redis 读回列表时能还原元素类型。
        List<CategorySortVO> result = new ArrayList<>(categories.size());
        for (BlogCategory category : categories) {
            CategorySortVO item = new CategorySortVO();
            item.setId(category.getCategoryId());
            item.setLabel(category.getCategoryName());
            item.setSortOrder(category.getSortOrder());
            result.add(item);
        }
        return result;
    }

    /**
     * 批量修改分类排序。
     *
     * @param ids 按目标顺序排列的全部分类 ID
     */
    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "articleCategories", allEntries = true),
            @CacheEvict(value = "articleList", allEntries = true),
            @CacheEvict(value = "blogReport", allEntries = true)
    })
    public void batchUpdateSortOrder(List<Long> ids) {
        // 1. 按展示顺序锁定全部分类，包含隐藏分类。
        List<Long> currentIds = baseMapper.selectObjs(new LambdaQueryWrapper<BlogCategory>()
                .select(BlogCategory::getCategoryId)
                .orderByAsc(BlogCategory::getSortOrder, BlogCategory::getCategoryId)
                .last("FOR UPDATE"));

        // 2. 确认提交的列表包含全部分类。
        if (currentIds.size() != ids.size() || !new HashSet<>(ids).containsAll(currentIds)) {
            throw new IllegalArgumentException("请提交所有分类的 ID，每个 ID 仅出现一次");
        }

        // 3. 顺序有变化时，按提交顺序从 0 开始重新排序。
        if (!currentIds.equals(ids)) {
            baseMapper.updateOrder(ids);
        }
    }

    /**
     * 检查并锁定所选分类。
     *
     * @param ids 分类 ID 列表
     */
    private void checkCategoryIds(List<Long> ids) {
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        List<Long> lockedIds = baseMapper.selectObjs(new LambdaQueryWrapper<BlogCategory>()
                .select(BlogCategory::getCategoryId)
                .in(BlogCategory::getCategoryId, ids)
                .orderByAsc(BlogCategory::getCategoryId)
                .last("FOR UPDATE"));
        if (lockedIds.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分类不存在");
        }
    }
}
