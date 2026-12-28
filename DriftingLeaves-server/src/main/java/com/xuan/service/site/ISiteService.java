package com.xuan.service.site;

import com.xuan.vo.site.SiteVO;

/**
 * 三站公共资料服务接口。
 */
public interface ISiteService {

    /**
     * 查询当前站点可展示的公共资料。
     *
     * @param siteCode 已核验的站点编码
     * @return 公开设置、站长名片和社交链接
     */
    SiteVO getSite(String siteCode);
}
