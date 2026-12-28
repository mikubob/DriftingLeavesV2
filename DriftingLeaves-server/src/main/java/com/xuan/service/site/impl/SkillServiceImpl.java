package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.dto.site.SkillDTO;
import com.xuan.entity.site.CvSkill;
import com.xuan.mapper.site.SkillMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.site.ISkillService;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.validator.site.SiteIconValidator;
import com.xuan.vo.site.PublicSkillVO;
import com.xuan.vo.site.SkillVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;

/**
 * 简历技能服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SkillServiceImpl implements ISkillService {

    private final SkillMapper skillMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SiteIconValidator siteIconValidator;

    /**
     * 分页查询简历站可展示的技能。
     *
     * @param skillPageQueryDTO 分页参数
     * @return 技能分页结果
     */
    @Override
    public IPage<PublicSkillVO> pagePublicSkills(PageQueryDTO skillPageQueryDTO) {
        // 1. 按展示顺序读取当前页，只查询公开字段。
        Page<CvSkill> page = skillMapper.selectPage(
                new Page<>(skillPageQueryDTO.getPage(), skillPageQueryDTO.getPageSize()),
                new LambdaQueryWrapper<CvSkill>()
                    .select(CvSkill::getSkillId, CvSkill::getName, CvSkill::getDescription,
                            CvSkill::getIcon, CvSkill::getSortOrder)
                    .eq(CvSkill::getStatus, 1)
                    .orderByAsc(CvSkill::getSortOrder, CvSkill::getSkillId));

        // 2. 保留前端图标键，图片地址不合法时交给页面使用默认图标。
        return page.convert(skill -> {
            PublicSkillVO item = BeanUtil.copyProperties(skill, PublicSkillVO.class);
            String icon = skill.getIcon();
            if (icon != null && !siteIconValidator.isIconKey(icon)) {
                item.setIcon(UrlUtil.publicImageUrl(icon));
            }
            return item;
        });
    }

    /**
     * 按展示顺序查找后台简历技能。
     *
     * @param skillQueryDTO 简历技能筛选条件
     * @return 包含隐藏项的匹配结果
     */
    @Override
    public List<SkillVO> listSkills(CatalogQueryDTO skillQueryDTO) {
        // 1. 关键词按字面匹配，避免把百分号和下划线解释为通配符。
        saTokenAuthorization.requireAdminAll("cv:skill:query");
        String keyword = LikeUtil.escape(skillQueryDTO.getKeyword());
        Long skillId = skillQueryDTO.getId();
        LambdaQueryWrapper<CvSkill> query = new LambdaQueryWrapper<CvSkill>()
                .eq(skillId != null, CvSkill::getSkillId, skillId)
                .eq(skillQueryDTO.getStatus() != null, CvSkill::getStatus, skillQueryDTO.getStatus())
                .like(keyword != null, CvSkill::getName, keyword)
                .orderByAsc(CvSkill::getSortOrder, CvSkill::getSkillId);

        // 2. 未传筛选条件时保留隐藏项，供两端拖动排序。
        return BeanUtil.copyToList(skillMapper.selectList(query), SkillVO.class);
    }

    /**
     * 校验后新增简历技能。
     *
     * @param skillDTO 简历技能表单
     * @return 含 ID 和维护时间的简历技能
     */
    @Override
    @Transactional
    public SkillVO addSkill(SkillDTO skillDTO) {
        // 1. 检查操作权限，再按当前账号的文件范围核对图片。
        saTokenAuthorization.requireAdminAll("cv:skill:create");
        siteIconValidator.check(skillDTO.getIcon());

        // 2. 保存后返回生成的主键和维护时间。
        CvSkill skill = BeanUtil.copyProperties(skillDTO, CvSkill.class);
        skillMapper.insert(skill);
        return BeanUtil.copyProperties(skill, SkillVO.class);
    }

    /**
     * 按完整表单更新简历技能，允许清空可选字段。
     *
     * @param skillId 简历技能 ID
     * @param skillDTO 简历技能表单
     * @return 保存后的简历技能
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SkillVO updateSkill(Long skillId, SkillDTO skillDTO) {
        // 1. 只更新已存在的记录，失效的 ID 不得创建新记录。
        saTokenAuthorization.requireAdminAll("cv:skill:update");
        checkSkillIds(List.of(skillId));
        siteIconValidator.check(skillDTO.getIcon());

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        int updated = skillMapper.update(new CvSkill(), new LambdaUpdateWrapper<CvSkill>()
                .eq(CvSkill::getSkillId, skillId)
                .set(CvSkill::getName, skillDTO.getName())
                .set(CvSkill::getDescription, skillDTO.getDescription())
                .set(CvSkill::getIcon, skillDTO.getIcon())
                .set(CvSkill::getSortOrder, skillDTO.getSortOrder())
                .set(CvSkill::getStatus, skillDTO.getStatus()));

        // 3. 驱动可能只返回变化行数。用最新提交的数据区分原值保存和记录已删除。
        if (updated == 0) {
            checkSkillIds(List.of(skillId));
        }
        return BeanUtil.copyProperties(skillMapper.selectById(skillId), SkillVO.class);
    }

    /**
     * 核齐整批目标后只更新状态有变化的记录。
     *
     * @param skillIds 简历技能 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateSkillStatus(List<Long> skillIds, Integer status) {
        // 1. 任意一项不存在时整批拒绝。
        saTokenAuthorization.requireAdminAll("cv:skill:update");
        checkSkillIds(skillIds);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = skillMapper.update(new CvSkill(), new LambdaUpdateWrapper<CvSkill>()
                .in(CvSkill::getSkillId, skillIds)
                .ne(CvSkill::getStatus, status)
                .set(CvSkill::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < skillIds.size()) {
            checkSkillIds(skillIds);
        }
    }

    /**
     * 核对完整集合，再按提交顺序从 0 重排。
     *
     * @param skillIds 全部简历技能的目标顺序
     */
    @Override
    @Transactional
    public void updateSkillOrder(List<Long> skillIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.requireAdminAll("cv:skill:update");
        List<Long> currentSkillIds = skillMapper.selectObjs(new LambdaQueryWrapper<CvSkill>()
                .select(CvSkill::getSkillId));
        if (skillIds.isEmpty() || currentSkillIds.size() != skillIds.size()
                || !new HashSet<>(skillIds).containsAll(currentSkillIds)) {
            throw new IllegalArgumentException("请提交全部简历技能的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        skillMapper.updateSkillOrder(skillIds);
    }

    /**
     * 整批删除简历技能，保留文件库中的原图。
     *
     * @param skillIds 所选简历技能 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteSkills(List<Long> skillIds) {
        // 1. 检查删除权限，确认所选简历技能全部存在。
        saTokenAuthorization.requireAdminAll("cv:skill:delete");
        checkSkillIds(skillIds);

        // 2. 核对后若有简历技能被其他请求删除，回滚本次已删除的记录。
        if (skillMapper.deleteByIds(skillIds) != skillIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历技能不存在");
        }
    }

    /**
     * 核对所选记录，缺少任一项时中止写入。
     *
     * @param skillIds 本次操作的简历技能 ID 列表
     */
    private void checkSkillIds(List<Long> skillIds) {
        if (skillIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        if (skillMapper.selectCount(new LambdaQueryWrapper<CvSkill>()
                .in(CvSkill::getSkillId, skillIds)) != skillIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历技能不存在");
        }
    }
}
