package xyz.xuan.server.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.server.mapper.SiteSettingMapper;
import xyz.xuan.server.service.SiteSettingService;
import org.springframework.stereotype.Service;

/**
 * 站点设置服务实现
 */
@Service("siteSettingService")
public class SiteSettingServiceImpl extends ServiceImpl<SiteSettingMapper, SiteSetting> implements SiteSettingService {
}
