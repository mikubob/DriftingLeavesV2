package com.xuan.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.BlogCategory;
import com.xuan.mapper.CategoryMapper;
import com.xuan.service.ICategoryService;
import com.xuan.vo.AdminCategoryVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 分类服务实现类。
 */
@Service
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, BlogCategory> implements ICategoryService {

    /**
     * 查询全部分类
     *
     * @return 分类列表，包含隐藏分类
     */
    @Override
    public List<AdminCategoryVO> listCategories() {
        // 1. 构建查询条件，按排序值升序排列，排序值相同时按分类 ID 升序排列。
        LambdaQueryWrapper<BlogCategory> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.orderByAsc(BlogCategory::getSortOrder, BlogCategory::getCategoryId);

        // 2. 查询全部分类并转换为后台分类列表。
        return list(queryWrapper).stream().map(AdminCategoryVO::from).toList();
    }
}
