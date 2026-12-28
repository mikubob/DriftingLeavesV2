package com.xuan.service.site;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.site.ConfigDTO;
import com.xuan.entity.site.BlogSiteConfig;
import com.xuan.vo.site.ConfigVO;

import java.util.List;

/**
 * 站点配置服务接口。
 */
public interface IConfigService extends IService<BlogSiteConfig> {

    /**
     * 查询站点及互动配置。
     *
     * @param configKey 指定配置键，不传时查询全部三种配置
     * @return 匹配的配置列表
     */
    List<ConfigVO> list(String configKey);

    /**
     * 保存指定配置，不改变已有审核结果。
     *
     * @param configKey 要保存的配置键
     * @param form 内容、说明和公开标记
     * @return 保存后的配置
     */
    ConfigVO update(String configKey, ConfigDTO form);
}
