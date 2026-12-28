package com.xuan.service.article.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.constant.CacheNames;
import com.xuan.dto.article.CategoryAddDTO;
import com.xuan.dto.article.CategoryDTO;
import com.xuan.dto.article.CategoryPageQueryDTO;
import com.xuan.entity.article.BlogArticle;
import com.xuan.entity.article.BlogCategory;
import com.xuan.mapper.article.ArticleMapper;
import com.xuan.mapper.article.CategoryMapper;
import com.xuan.service.article.ICategoryService;
import com.xuan.utils.LikeUtil;
import com.xuan.vo.article.CategorySortVO;
import com.xuan.vo.article.CategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * 分类服务实现类。分页和详情缓存键以 vo: 开头，避免读取旧版本缓存中的实体。
 */
@Service
@CacheConfig(cacheNames = CacheNames.ARTICLE_CATEGORIES)
@RequiredArgsConstructor
public class CategoryServiceImpl implements ICategoryService {

    private final CategoryMapper categoryMapper;
    private final ArticleMapper articleMapper;

    /**
     * 分页查询后台分类。
     *
     * @param categoryPageQueryDTO 分类分页查询参数
     * @return 分类分页结果
     */
    @Override
    @Cacheable(key = "'vo:page:' + #categoryPageQueryDTO.page + ':' + #categoryPageQueryDTO.pageSize + ':'"
            + " + (#categoryPageQueryDTO.keyword == null ? '' : #categoryPageQueryDTO.keyword) + ':'"
            + " + (#categoryPageQueryDTO.status == null ? '' : #categoryPageQueryDTO.status)")
    public IPage<CategoryVO> pageCategories(CategoryPageQueryDTO categoryPageQueryDTO) {
        // 1. 按分类名称做字面包含匹配，% 和 _ 均按普通字符处理。
        String keyword = LikeUtil.escape(categoryPageQueryDTO.getKeyword());

        // 2. 由 MyBatis-Plus 分页插件按相同条件统计总数并查询当前页。
        Page<BlogCategory> page = new Page<>(categoryPageQueryDTO.getPage(), categoryPageQueryDTO.getPageSize());
        return categoryMapper.selectPage(page, new LambdaQueryWrapper<BlogCategory>()
                .like(keyword != null, BlogCategory::getCategoryName, keyword)
                .eq(categoryPageQueryDTO.getStatus() != null, BlogCategory::getStatus, categoryPageQueryDTO.getStatus())
                .orderByAsc(BlogCategory::getSortOrder, BlogCategory::getCategoryId))
                .convert(this::toCategoryVO);
    }

    /**
     * 查询分类详情。
     *
     * @param categoryId 分类 ID
     * @return 分类详情
     */
    @Override
    @Cacheable(key = "'vo:detail:' + #categoryId")
    public CategoryVO getCategoryById(Long categoryId) {
        BlogCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分类不存在");
        }
        return toCategoryVO(category);
    }

    /**
     * 新增分类，沿用表单指定的展示状态和排序值。
     *
     * @param categoryAddDTO 新增分类参数
     * @return 包含生成的主键和时间字段的分类
     */
    @Override
    @EvictCategoryCaches
    public CategoryVO addCategory(CategoryAddDTO categoryAddDTO) {
        BlogCategory category = BlogCategory.builder()
                .categoryName(categoryAddDTO.getCategoryName())
                .slug(categoryAddDTO.getSlug())
                .description(categoryAddDTO.getDescription())
                .sortOrder(categoryAddDTO.getSortOrder())
                .status(categoryAddDTO.getStatus())
                .build();

        categoryMapper.insert(category);
        return toCategoryVO(category);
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
    @EvictCategoryCaches
    public CategoryVO updateCategory(Long categoryId, CategoryDTO categoryDTO) {
        // 1. 显式设置 description，允许传 null 清空介绍，保留展示状态和文章关联。
        categoryMapper.update(new LambdaUpdateWrapper<BlogCategory>()
                .eq(BlogCategory::getCategoryId, categoryId)
                .set(BlogCategory::getCategoryName, categoryDTO.getCategoryName())
                .set(BlogCategory::getSlug, categoryDTO.getSlug())
                .set(BlogCategory::getDescription, categoryDTO.getDescription())
                .set(BlogCategory::getSortOrder, categoryDTO.getSortOrder()));

        // 2. 查询修改后的分类，返回数据库维护的更新时间。
        return getCategoryById(categoryId);
    }

    /**
     * 先清空所选分类的文章引用，再按实际删除数量核齐整批。
     *
     * @param categoryIds 分类 ID 列表
     */
    @Override
    @Transactional
    @EvictCategoryCaches
    public void batchDeleteCategories(List<Long> categoryIds) {
        // 1. 检查所选分类是否全部存在。
        checkCategoryIds(categoryIds);

        // 2. 清空文章的分类 ID，保留文章。
        articleMapper.update(new LambdaUpdateWrapper<BlogArticle>()
                .in(BlogArticle::getCategoryId, categoryIds)
                .set(BlogArticle::getCategoryId, null));

        // 3. 核对后若有分类被其他请求删除，本次删除和文章关联变更一起回滚。
        if (categoryMapper.deleteByIds(categoryIds) != categoryIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分类不存在");
        }
    }

    /**
     * 批量修改分类状态。
     *
     * @param categoryIds 分类 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @EvictCategoryCaches
    public void batchUpdateCategoryStatus(List<Long> categoryIds, Integer status) {
        // 1. 检查所选分类是否全部存在。
        checkCategoryIds(categoryIds);

        // 2. 仅修改状态发生变化的分类。
        int updated = categoryMapper.update(new LambdaUpdateWrapper<BlogCategory>()
                .in(BlogCategory::getCategoryId, categoryIds)
                .ne(BlogCategory::getStatus, status)
                .set(BlogCategory::getStatus, status));

        // 3. 状态相同也会少更新，只有目标缺失时才整批回滚。
        if (updated < categoryIds.size()) {
            checkCategoryIds(categoryIds);
        }
    }

    /**
     * 查询后台分类排序。
     *
     * @return 包含隐藏分类的完整排序列表
     */
    @Override
    @Cacheable(key = "'sortOrder'")
    public List<CategorySortVO> listCategorySortOrder() {
        // 1. 隐藏分类也参与排序。排序值相同时按 ID 排列，确保两端读取顺序一致。
        List<BlogCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<BlogCategory>()
                .select(BlogCategory::getCategoryId, BlogCategory::getCategoryName, BlogCategory::getSortOrder)
                .orderByAsc(BlogCategory::getSortOrder, BlogCategory::getCategoryId));

        // 2. 用 ArrayList 保存排序项，确保 Redis 读回列表时能还原元素类型。
        List<CategorySortVO> categorySortItems = new ArrayList<>(categories.size());
        for (BlogCategory category : categories) {
            CategorySortVO item = new CategorySortVO();
            item.setId(category.getCategoryId());
            item.setLabel(category.getCategoryName());
            item.setSortOrder(category.getSortOrder());
            categorySortItems.add(item);
        }
        return categorySortItems;
    }

    /**
     * 核齐全部分类，再按提交顺序消除并列值和空档。
     *
     * @param categoryIds 按目标顺序排列的全部分类 ID
     */
    @Override
    @Transactional
    @EvictCategoryCaches
    public void updateCategoryOrder(List<Long> categoryIds) {
        // 1. 隐藏分类也参与排序，不能只提交当前页或筛选后的结果。
        List<Long> currentCategoryIds = categoryMapper.selectObjs(new LambdaQueryWrapper<BlogCategory>()
                .select(BlogCategory::getCategoryId));
        if (categoryIds.isEmpty() || currentCategoryIds.size() != categoryIds.size()
                || !new HashSet<>(categoryIds).containsAll(currentCategoryIds)) {
            throw new IllegalArgumentException("请提交所有分类的 ID，每个 ID 仅出现一次");
        }

        // 2. 相对顺序相同也可能有并列值或空档，统一按列表下标从 0 编号。
        categoryMapper.updateCategoryOrder(categoryIds);
    }

    /**
     * 分页、详情和写入响应共用分类字段映射。
     *
     * @param category 已读取或插入的分类
     * @return 对外展示的分类资料
     */
    private CategoryVO toCategoryVO(BlogCategory category) {
        return BeanUtil.copyProperties(category, CategoryVO.class);
    }

    /**
     * 核对所选分类。
     *
     * @param categoryIds 分类 ID 列表
     */
    private void checkCategoryIds(List<Long> categoryIds) {
        if (categoryIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (categoryMapper.selectCount(new LambdaQueryWrapper<BlogCategory>()
                .in(BlogCategory::getCategoryId, categoryIds)) != categoryIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分类不存在");
        }
    }

    /**
     * 分类变更后清理分类、文章列表和报表，保留文章详情和归档。
     */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @CacheEvict(cacheNames = {CacheNames.ARTICLE_CATEGORIES, CacheNames.ARTICLE_LIST, CacheNames.BLOG_REPORT},
            allEntries = true)
    private @interface EvictCategoryCaches {
    }
}
