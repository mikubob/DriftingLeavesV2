package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.PageView;
import xyz.xuan.mapper.PageViewMapper;
import xyz.xuan.service.PageViewService;
import org.springframework.stereotype.Service;

/**
 * 页面访问记录服务实现
 */
@Service("pageViewService")
public class PageViewServiceImpl extends ServiceImpl<PageViewMapper, PageView> implements PageViewService {
}
