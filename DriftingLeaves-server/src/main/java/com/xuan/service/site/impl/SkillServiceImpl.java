package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.entity.site.CvSkill;
import com.xuan.mapper.site.SkillMapper;
import com.xuan.service.site.ISkillService;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.PublicSkillVO;
import org.springframework.stereotype.Service;

/**
 * 简历技能服务实现类。
 */
@Service
public class SkillServiceImpl extends ServiceImpl<SkillMapper, CvSkill> implements ISkillService {

    /**
     * 分页查询简历站可展示的技能。
     *
     * @param queryDTO 分页参数
     * @return 技能分页结果
     */
    @Override
    public Page<PublicSkillVO> publicList(PageQueryDTO queryDTO) {
        // 1. 按展示顺序读取当前页，只查询公开字段。
        Page<CvSkill> page = lambdaQuery()
                .select(CvSkill::getSkillId, CvSkill::getName, CvSkill::getDescription,
                        CvSkill::getIcon, CvSkill::getSortOrder)
                .eq(CvSkill::getStatus, 1)
                .orderByAsc(CvSkill::getSortOrder, CvSkill::getSkillId)
                .page(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()));

        // 2. 保留前端图标键，图片地址不合法时交给页面使用默认图标。
        Page<PublicSkillVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(skill -> {
            PublicSkillVO item = BeanUtil.copyProperties(skill, PublicSkillVO.class);
            String icon = skill.getIcon();
            if (icon != null && !icon.matches("[a-zA-Z0-9_-]+")) {
                item.setIcon(UrlUtil.publicImageUrl(icon));
            }
            return item;
        }).toList());
        return result;
    }
}
