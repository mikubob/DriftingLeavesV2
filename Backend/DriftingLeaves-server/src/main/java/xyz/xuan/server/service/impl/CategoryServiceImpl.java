package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.server.mapper.CategoryMapper;
import xyz.xuan.server.service.CategoryService;
import org.springframework.stereotype.Service;

/**
 * 文章分类服务实现
 */
@Service("categoryService")
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements CategoryService {
}
