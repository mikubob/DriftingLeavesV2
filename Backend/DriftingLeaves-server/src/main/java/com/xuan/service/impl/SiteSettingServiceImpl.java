package com.xuan.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.SiteSetting;
import com.xuan.mapper.SiteSettingMapper;
import com.xuan.service.SiteSettingService;
import org.springframework.stereotype.Service;

/**
 * 站点设置服务实现
 */
@Service("siteSettingService")
public class SiteSettingServiceImpl extends ServiceImpl<SiteSettingMapper, SiteSetting> implements SiteSettingService {
}
