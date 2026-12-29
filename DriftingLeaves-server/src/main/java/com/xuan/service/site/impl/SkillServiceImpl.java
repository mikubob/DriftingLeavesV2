package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.PageQueryDTO;
import com.xuan.dto.SkillDTO;
import com.xuan.entity.site.CvSkill;
import com.xuan.mapper.site.SkillMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.ISkillService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.PublicSkillVO;
import com.xuan.vo.site.SkillVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 简历技能服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SkillServiceImpl implements ISkillService {

    private final SkillMapper skillMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;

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
            if (icon != null && !icon.matches("[a-zA-Z0-9_-]+")) {
                item.setIcon(UrlUtil.publicImageUrl(icon));
            }
            return item;
        });
    }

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

    @Override
    @Transactional
    public SkillVO addSkill(SkillDTO skillDTO) {
        // 1. 检查操作权限，再按当前账号的文件范围核对图片。
        saTokenAuthorization.requireAdminAll("cv:skill:create");
        fileService.checkIcon(skillDTO.getIcon());

        // 2. 保存后返回生成的主键和维护时间。
        CvSkill skill = BeanUtil.copyProperties(skillDTO, CvSkill.class);
        skillMapper.insert(skill);
        return BeanUtil.copyProperties(skill, SkillVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SkillVO updateSkill(Long skillId, SkillDTO skillDTO) {
        // 1. 先检查权限和表单，目标是否存在由更新后回读判断。
        saTokenAuthorization.requireAdminAll("cv:skill:update");
        fileService.checkIcon(skillDTO.getIcon());

        // 2. 可空字段显式赋值，防止清空后仍显示旧内容。
        CvSkill changes = BeanUtil.copyProperties(skillDTO, CvSkill.class);
        skillMapper.update(changes, new LambdaUpdateWrapper<CvSkill>()
                .eq(CvSkill::getSkillId, skillId)
                .set(changes.getDescription() == null, CvSkill::getDescription, null)
                .set(changes.getIcon() == null, CvSkill::getIcon, null));

        // 3. 原值保存也可能影响零行，直接用回读结果判断记录是否还在。
        CvSkill skill = skillMapper.selectById(skillId);
        if (skill == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历技能不存在");
        }
        return BeanUtil.copyProperties(skill, SkillVO.class);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateSkillStatus(List<Long> skillIds, Integer status) {
        // 1. 核对操作权限，空列表不执行更新。
        saTokenAuthorization.requireAdminAll("cv:skill:update");
        IdUtil.requireIds(skillIds);

        // 2. 跳过状态相同的记录，保留原更新时间。
        int updated = skillMapper.update(new CvSkill(), new LambdaUpdateWrapper<CvSkill>()
                .in(CvSkill::getSkillId, skillIds)
                .ne(CvSkill::getStatus, status)
                .set(CvSkill::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < skillIds.size() && skillMapper.selectCount(new LambdaQueryWrapper<CvSkill>()
                .in(CvSkill::getSkillId, skillIds)) != skillIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历技能不存在");
        }
    }

    @Override
    @Transactional
    public void updateSkillOrder(List<Long> skillIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.requireAdminAll("cv:skill:update");
        List<Long> currentSkillIds = skillMapper.selectObjs(new LambdaQueryWrapper<CvSkill>()
                .select(CvSkill::getSkillId));
        if (!IdUtil.isCompleteOrder(skillIds, currentSkillIds)) {
            throw new IllegalArgumentException("请提交全部简历技能的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        skillMapper.updateSkillOrder(skillIds);
    }

    @Override
    @Transactional
    public void batchDeleteSkills(List<Long> skillIds) {
        // 1. 先核对删除权限，空列表不执行删除。
        saTokenAuthorization.requireAdminAll("cv:skill:delete");
        IdUtil.requireIds(skillIds);

        // 2. 用实际删除行数核齐整批，缺少任一项时回滚。
        if (skillMapper.deleteByIds(skillIds) != skillIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简历技能不存在");
        }
    }
}
