package xyz.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import xyz.xuan.entity.SiteSetting;
import xyz.xuan.mapper.SiteSettingMapper;
import xyz.xuan.service.SiteSettingService;
import org.springframework.stereotype.Service;

/**
 * 站点设置服务实现
 */
@Service("siteSettingService")
public class SiteSettingServiceImpl extends ServiceImpl<SiteSettingMapper, SiteSetting> implements SiteSettingService {
}
