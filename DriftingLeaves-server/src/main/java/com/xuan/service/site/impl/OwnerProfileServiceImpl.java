package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.site.OwnerProfileDTO;
import com.xuan.entity.site.SiteOwnerProfile;
import com.xuan.mapper.site.OwnerProfileMapper;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.IOwnerProfileService;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.AdminProfileVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;

/**
 * 维护三站共用的唯一名片，不访问登录账号的邮箱。
 */
@Service
@RequiredArgsConstructor
public class OwnerProfileServiceImpl extends ServiceImpl<OwnerProfileMapper, SiteOwnerProfile>
        implements IOwnerProfileService {

    private static final long PROFILE_ID = 1L;

    private final SiteAccess siteAccess;
    private final IFileService fileService;

    /**
     * 读取固定编号的站长资料。
     *
     * @return 尚未填写时返回 null
     */
    @Override
    public AdminProfileVO detail() {
        siteAccess.checkAll("site:ownerProfile:query");
        SiteOwnerProfile profile = getById(PROFILE_ID);
        return profile == null ? null : BeanUtil.copyProperties(profile, AdminProfileVO.class);
    }

    /**
     * 首次填写时创建名片，再次保存时允许清空可选资料。
     *
     * @param form 站长公开资料
     * @return 保存后的名片
     */
    @Override
    @Transactional
    public AdminProfileVO save(OwnerProfileDTO form) {
        // 1. 等授权变更完成，再按当前文件范围核对头像。
        siteAccess.lockForWrite("site:ownerProfile:update", true);
        fileService.checkPublicImage(form.getAvatar());
        if ((form.getWebsite() != null && !UrlUtil.isWebUrl(URI.create(form.getWebsite())))
                || (form.getGithubUrl() != null && !UrlUtil.isWebUrl(URI.create(form.getGithubUrl())))) {
            throw new IllegalArgumentException("请填写有效的个人网站或 GitHub 主页地址");
        }

        // 2. 只维护单站记录，公开邮箱不触发账号换绑或会话注销。
        SiteOwnerProfile profile = BeanUtil.copyProperties(form, SiteOwnerProfile.class);
        profile.setProfileId(PROFILE_ID);
        saveOrUpdate(profile);
        return BeanUtil.copyProperties(getById(PROFILE_ID), AdminProfileVO.class);
    }
}
