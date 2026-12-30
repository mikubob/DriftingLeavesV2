package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.PageView;
import com.xuan.mapper.PageViewMapper;
import com.xuan.service.PageViewService;
import org.springframework.stereotype.Service;

/**
 * 页面访问记录服务实现
 */
@Service("pageViewService")
public class PageViewServiceImpl extends ServiceImpl<PageViewMapper, PageView> implements PageViewService {
}
