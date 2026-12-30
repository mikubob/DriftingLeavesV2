package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.server.mapper.PageViewMapper;
import xyz.xuan.server.service.PageViewService;
import org.springframework.stereotype.Service;

/**
 * 页面访问记录服务实现
 */
@Service("pageViewService")
public class PageViewServiceImpl extends ServiceImpl<PageViewMapper, PageView> implements PageViewService {
}
