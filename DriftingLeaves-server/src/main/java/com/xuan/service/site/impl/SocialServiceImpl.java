package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.lang.Validator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.site.SocialDTO;
import com.xuan.entity.site.HomeSocialLink;
import com.xuan.mapper.site.SocialMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.site.ISocialService;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.validator.site.SiteIconValidator;
import com.xuan.vo.site.SocialVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.HashSet;
import java.util.List;

/**
 * 社交链接服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SocialServiceImpl implements ISocialService {

    private final SocialMapper socialMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SiteIconValidator siteIconValidator;

    /**
     * 按展示顺序查找后台社交链接。
     *
     * @param socialLinkQueryDTO 社交链接筛选条件
     * @return 包含隐藏项的匹配结果
     */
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

    /**
     * 校验后新增社交链接。
     *
     * @param socialDTO 社交链接表单
     * @return 含 ID 和维护时间的社交链接
     */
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

    /**
     * 按完整表单更新社交链接，允许清空可选字段。
     *
     * @param socialId 社交链接 ID
     * @param socialDTO 社交链接表单
     * @return 保存后的社交链接
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SocialVO updateSocialLink(Long socialId, SocialDTO socialDTO) {
        // 1. 只更新已存在的记录，失效的 ID 不得创建新记录。
        saTokenAuthorization.requireAdminAll("home:social:update");
        checkSocialLinkIds(List.of(socialId));
        checkSocial(socialDTO);

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        int updated = socialMapper.update(new HomeSocialLink(), new LambdaUpdateWrapper<HomeSocialLink>()
                .eq(HomeSocialLink::getSocialId, socialId)
                .set(HomeSocialLink::getName, socialDTO.getName())
                .set(HomeSocialLink::getIcon, socialDTO.getIcon())
                .set(HomeSocialLink::getUrl, socialDTO.getUrl())
                .set(HomeSocialLink::getSortOrder, socialDTO.getSortOrder())
                .set(HomeSocialLink::getStatus, socialDTO.getStatus()));

        // 3. 驱动可能只返回变化行数。用最新提交的数据区分原值保存和记录已删除。
        if (updated == 0) {
            checkSocialLinkIds(List.of(socialId));
        }
        return BeanUtil.copyProperties(socialMapper.selectById(socialId), SocialVO.class);
    }

    /**
     * 核齐整批目标后只更新状态有变化的记录。
     *
     * @param socialIds 社交链接 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateSocialLinkStatus(List<Long> socialIds, Integer status) {
        // 1. 任意一项不存在时整批拒绝。
        saTokenAuthorization.requireAdminAll("home:social:update");
        checkSocialLinkIds(socialIds);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = socialMapper.update(new HomeSocialLink(), new LambdaUpdateWrapper<HomeSocialLink>()
                .in(HomeSocialLink::getSocialId, socialIds)
                .ne(HomeSocialLink::getStatus, status)
                .set(HomeSocialLink::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < socialIds.size()) {
            checkSocialLinkIds(socialIds);
        }
    }

    /**
     * 核对完整集合，再按提交顺序从 0 重排。
     *
     * @param socialIds 全部社交链接的目标顺序
     */
    @Override
    @Transactional
    public void updateSocialLinkOrder(List<Long> socialIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.requireAdminAll("home:social:update");
        List<Long> currentSocialIds = socialMapper.selectObjs(new LambdaQueryWrapper<HomeSocialLink>()
                .select(HomeSocialLink::getSocialId));
        if (socialIds.isEmpty() || currentSocialIds.size() != socialIds.size()
                || !new HashSet<>(socialIds).containsAll(currentSocialIds)) {
            throw new IllegalArgumentException("请提交全部社交链接的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        socialMapper.updateSocialOrder(socialIds);
    }

    /**
     * 整批删除社交链接，保留文件库中的原图。
     *
     * @param socialIds 所选社交链接 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteSocialLinks(List<Long> socialIds) {
        // 1. 检查删除权限，确认所选社交链接全部存在。
        saTokenAuthorization.requireAdminAll("home:social:delete");
        checkSocialLinkIds(socialIds);

        // 2. 核对后若有社交链接被其他请求删除，回滚本次已删除的记录。
        if (socialMapper.deleteByIds(socialIds) != socialIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "社交链接不存在");
        }
    }

    /**
     * 核对所选记录，缺少任一项时中止写入。
     *
     * @param socialIds 本次操作的社交链接 ID 列表
     */
    private void checkSocialLinkIds(List<Long> socialIds) {
        if (socialIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (socialMapper.selectCount(new LambdaQueryWrapper<HomeSocialLink>()
                .in(HomeSocialLink::getSocialId, socialIds)) != socialIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "社交链接不存在");
        }
    }

    /**
     * 邮箱链接只允许一个收件人，禁止夹带抄送、主题或编码后的分隔符。
     *
     * @param socialDTO 平台图标及跳转地址
     */
    private void checkSocial(SocialDTO socialDTO) {
        siteIconValidator.check(socialDTO.getIcon());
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
