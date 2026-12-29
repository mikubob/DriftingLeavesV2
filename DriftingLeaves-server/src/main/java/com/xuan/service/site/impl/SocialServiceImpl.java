package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.lang.Validator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.SocialDTO;
import com.xuan.entity.site.HomeSocialLink;
import com.xuan.mapper.site.SocialMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.ISocialService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.SocialVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;

/**
 * 社交链接服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SocialServiceImpl implements ISocialService {

    private final SocialMapper socialMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;

    @Override
    public List<SocialVO> listSocialLinks(CatalogQueryDTO socialLinkQueryDTO) {
        // 1. 关键词按字面匹配，避免把百分号和下划线解释为通配符。
        saTokenAuthorization.requireAdminAll("home:social:query");
        String keyword = LikeUtil.escape(socialLinkQueryDTO.getKeyword());
        Long socialId = socialLinkQueryDTO.getId();
        LambdaQueryWrapper<HomeSocialLink> query = new LambdaQueryWrapper<HomeSocialLink>()
                .eq(socialId != null, HomeSocialLink::getSocialId, socialId)
                .eq(socialLinkQueryDTO.getStatus() != null, HomeSocialLink::getStatus, socialLinkQueryDTO.getStatus())
                .like(keyword != null, HomeSocialLink::getName, keyword)
                .orderByAsc(HomeSocialLink::getSortOrder, HomeSocialLink::getSocialId);

        // 2. 未传筛选条件时保留隐藏项，供两端拖动排序。
        return BeanUtil.copyToList(socialMapper.selectList(query), SocialVO.class);
    }

    @Override
    @Transactional
    public SocialVO addSocialLink(SocialDTO socialDTO) {
        // 1. 检查操作权限，再按当前账号的文件范围核对图片。
        saTokenAuthorization.requireAdminAll("home:social:create");
        checkSocial(socialDTO);

        // 2. 保存后返回生成的主键和维护时间。
        HomeSocialLink social = BeanUtil.copyProperties(socialDTO, HomeSocialLink.class);
        socialMapper.insert(social);
        return BeanUtil.copyProperties(social, SocialVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SocialVO updateSocialLink(Long socialId, SocialDTO socialDTO) {
        // 1. 先检查权限和表单，目标是否存在由更新后回读判断。
        saTokenAuthorization.requireAdminAll("home:social:update");
        checkSocial(socialDTO);

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        HomeSocialLink changes = BeanUtil.copyProperties(socialDTO, HomeSocialLink.class);
        socialMapper.update(changes, new LambdaUpdateWrapper<HomeSocialLink>()
                .eq(HomeSocialLink::getSocialId, socialId)
                .set(changes.getIcon() == null, HomeSocialLink::getIcon, null));

        // 3. 原值保存也可能影响零行，直接用回读结果判断记录是否还在。
        HomeSocialLink social = socialMapper.selectById(socialId);
        if (social == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "社交链接不存在");
        }
        return BeanUtil.copyProperties(social, SocialVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateSocialLinkStatus(List<Long> socialIds, Integer status) {
        // 1. 核对操作权限，空列表不执行更新。
        saTokenAuthorization.requireAdminAll("home:social:update");
        IdUtil.requireIds(socialIds);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = socialMapper.update(new HomeSocialLink(), new LambdaUpdateWrapper<HomeSocialLink>()
                .in(HomeSocialLink::getSocialId, socialIds)
                .ne(HomeSocialLink::getStatus, status)
                .set(HomeSocialLink::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < socialIds.size() && socialMapper.selectCount(new LambdaQueryWrapper<HomeSocialLink>()
                .in(HomeSocialLink::getSocialId, socialIds)) != socialIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "社交链接不存在");
        }
    }

    @Override
    @Transactional
    public void updateSocialLinkOrder(List<Long> socialIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.requireAdminAll("home:social:update");
        List<Long> currentSocialIds = socialMapper.selectObjs(new LambdaQueryWrapper<HomeSocialLink>()
                .select(HomeSocialLink::getSocialId));
        if (!IdUtil.isCompleteOrder(socialIds, currentSocialIds)) {
            throw new IllegalArgumentException("请提交全部社交链接的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        socialMapper.updateSocialOrder(socialIds);
    }

    @Override
    @Transactional
    public void batchDeleteSocialLinks(List<Long> socialIds) {
        // 1. 先核对删除权限，空列表不执行删除。
        saTokenAuthorization.requireAdminAll("home:social:delete");
        IdUtil.requireIds(socialIds);

        // 2. 用实际删除行数核齐整批，缺少任一项时回滚。
        if (socialMapper.deleteByIds(socialIds) != socialIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "社交链接不存在");
        }
    }

    /**
     * 邮箱链接只允许一个收件人，禁止夹带抄送、主题或编码后的分隔符。
     *
     * @param socialDTO 平台图标及跳转地址
     */
    private void checkSocial(SocialDTO socialDTO) {
        fileService.checkIcon(socialDTO.getIcon());
        String url = socialDTO.getUrl();
        if (url.startsWith("mailto:")) {
            String email = url.substring("mailto:".length());
            if (email.length() > 254 || !email.matches("[^,;?&#%\\s]+") || !Validator.isEmail(email)) {
                throw new IllegalArgumentException("邮箱链接只能包含一个邮箱");
            }
        } else if (!UrlUtil.isWebUrl(URI.create(url))) {
            throw new IllegalArgumentException("社交链接地址不合法");
        }
    }
}
