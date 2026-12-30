package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.Category;
import xyz.xuan.mapper.CategoryMapper;
import xyz.xuan.service.CategoryService;
import org.springframework.stereotype.Service;

/**
 * 文章分类服务实现
 */
@Service("categoryService")
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements CategoryService {
}
