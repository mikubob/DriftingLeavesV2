package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.CategoryTagDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.CategoryMapper;
import xyz.xuan.server.service.CategoryService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 维护分类资料、显示顺序和文章关联
 */
@Service("categoryService")
@RequiredArgsConstructor
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements CategoryService {

    private final CategoryMapper categoryMapper;
    private final ArticleMapper articleMapper;

    /**
     * 按名称、别名和显示状态筛选分类，同序按 ID 升序
     *
     * @param categoryQueryDTO 分页和筛选条件
     * @return 分类分页结果
     */
    @Override
    public PageResult<CategoryTagVO> getCategoryPage(CategoryTagQueryDTO categoryQueryDTO) {
        Page<CategoryTagVO> page = new Page<>(categoryQueryDTO.getPageNum(), categoryQueryDTO.getPageSize());
        Page<CategoryTagVO> categories = categoryMapper.selectCategoryPage(page, categoryQueryDTO);
        return PageResult.from(categories);
    }

    /**
     * 读取分类详情和关联文章数，包含隐藏项
     *
     * @param categoryId 分类 ID
     * @return 分类详情
     * @throws BusinessException 分类不存在
     */
    @Override
    public CategoryTagVO getCategoryDetail(Long categoryId) {
        CategoryTagVO category = categoryMapper.selectCategoryDetail(categoryId);
        if (category == null) {
            throw new BusinessException(404, MessageConstants.CATEGORY_NOT_FOUND);
        }
        return category;
    }

    /**
     * 新增分类，使用默认显示状态和顺序
     *
     * @param categoryDTO 分类表单
     * @return 新增分类的 ID
     * @throws BusinessException 名称或别名重复，或保存失败
     */
    @Override
    public Long addCategory(CategoryTagDTO categoryDTO) {
        Category category = BeanUtil.copyProperties(categoryDTO, Category.class);
        category.setCategoryName(categoryDTO.getName().strip());
        try {
            boolean saved = save(category);
            if (!saved) {
                throw new BusinessException(500, "分类保存失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, "分类名称或别名重复");
        }
        return category.getId();
    }

    /**
     * 只更新名称和别名，保留排序和显示状态
     *
     * @param categoryId  分类 ID
     * @param categoryDTO 分类表单
     * @throws BusinessException 分类不存在或名称、别名重复
     */
    @Override
    public void updateCategory(Long categoryId, CategoryTagDTO categoryDTO) {
        Category category = BeanUtil.copyProperties(categoryDTO, Category.class);
        category.setId(categoryId);
        category.setCategoryName(categoryDTO.getName().strip());
        try {
            boolean updated = updateById(category);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.CATEGORY_NOT_FOUND);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, "分类名称或别名重复");
        }
    }

    /**
     * 仅调整提交的排序项，任一分类不存在时整批回滚
     *
     * @param items 分类排序项
     * @throws BusinessException 分类不存在
     */
    @Override
    @Transactional
    public void updateCategoryOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            Category category = BeanUtil.copyProperties(item, Category.class);
            boolean updated = updateById(category);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.CATEGORY_NOT_FOUND);
            }
        }
    }

    /**
     * 按去重后的 ID 批量显隐，更新数量不足时整批回滚
     *
     * @param categoryIds 分类 ID 列表
     * @param isVisible   0 隐藏，1 显示
     * @throws BusinessException 分类不存在
     */
    @Override
    @Transactional
    public void updateCategoryVisibility(List<Long> categoryIds, Integer isVisible) {
        Set<Long> uniqueIds = new LinkedHashSet<>(categoryIds);
        Category category = Category.builder().isVisible(isVisible).build();
        int updated = categoryMapper.update(category, Wrappers.<Category>lambdaUpdate()
                .in(Category::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.CATEGORY_NOT_FOUND);
        }
    }

    /**
     * 将所有关联文章（含回收站文章）设为未分类，再删除分类
     *
     * @param categoryIds 分类 ID 列表
     */
    @Override
    @Transactional
    public void deleteCategories(List<Long> categoryIds) {
        Set<Long> uniqueIds = new LinkedHashSet<>(categoryIds);
        articleMapper.update(null, Wrappers.<Article>lambdaUpdate()
                .set(Article::getCategoryId, null)
                .in(Article::getCategoryId, uniqueIds));
        removeByIds(uniqueIds);
    }
}
