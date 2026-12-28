package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.xuan.dto.site.OwnerProfileDTO;
import com.xuan.entity.site.SiteOwnerProfile;
import com.xuan.mapper.site.OwnerProfileMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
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
public class OwnerProfileServiceImpl implements IOwnerProfileService {

    private static final long PROFILE_ID = 1L;

    private final OwnerProfileMapper ownerProfileMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;

    /**
     * 读取固定编号的站长资料。
     *
     * @return 尚未填写时返回 null
     */
    @Override
    public AdminProfileVO getOwnerProfile() {
        saTokenAuthorization.requireAdminAll("site:ownerProfile:query");
        SiteOwnerProfile profile = ownerProfileMapper.selectById(PROFILE_ID);
        return profile == null ? null : BeanUtil.copyProperties(profile, AdminProfileVO.class);
    }

    /**
     * 首次填写时创建名片，再次保存时允许清空可选资料。
     *
     * @param ownerProfileDTO 站长公开资料
     * @return 保存后的名片
     */
    @Override
    @Transactional
    public AdminProfileVO saveOwnerProfile(OwnerProfileDTO ownerProfileDTO) {
        // 1. 核对管理权限，再按当前文件范围检查头像。
        saTokenAuthorization.requireAdminAll("site:ownerProfile:update");
        fileService.checkPublicImage(ownerProfileDTO.getAvatar());
        if ((ownerProfileDTO.getWebsite() != null && !UrlUtil.isWebUrl(URI.create(ownerProfileDTO.getWebsite())))
                || (ownerProfileDTO.getGithubUrl() != null && !UrlUtil.isWebUrl(URI.create(ownerProfileDTO.getGithubUrl())))) {
            throw new IllegalArgumentException("请填写有效的个人网站或 GitHub 主页地址");
        }

        // 2. 只维护单站记录，公开邮箱不触发账号换绑或会话注销。
        SiteOwnerProfile profile = BeanUtil.copyProperties(ownerProfileDTO, SiteOwnerProfile.class);
        profile.setProfileId(PROFILE_ID);
        ownerProfileMapper.insertOrUpdate(profile);
        return BeanUtil.copyProperties(ownerProfileMapper.selectById(PROFILE_ID), AdminProfileVO.class);
    }
}
