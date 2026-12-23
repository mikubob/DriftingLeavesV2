package com.xuan.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.BlogTag;
import com.xuan.vo.AdminTagVO;

import java.util.List;

/**
 * 标签服务接口
 */
public interface ITagService extends IService<BlogTag> {

    /**
     * 查询全部标签
     *
     * @return 标签列表
     */
    List<AdminTagVO> listTags();
}
