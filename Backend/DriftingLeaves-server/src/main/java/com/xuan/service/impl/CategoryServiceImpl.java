package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.Category;
import com.xuan.mapper.CategoryMapper;
import com.xuan.service.CategoryService;
import org.springframework.stereotype.Service;

/**
 * 文章分类服务实现
 */
@Service("categoryService")
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements CategoryService {
}
