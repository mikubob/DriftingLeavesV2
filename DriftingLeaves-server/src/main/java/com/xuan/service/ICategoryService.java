package com.xuan.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.BlogCategory;
import com.xuan.vo.AdminCategoryVO;

import java.util.List;

/**
 * 分类服务接口
 */
public interface ICategoryService extends IService<BlogCategory> {

    /**
     * 查询全部分类
     *
     * @return 分类列表，包含隐藏分类
     */
    List<AdminCategoryVO> listCategories();
}
