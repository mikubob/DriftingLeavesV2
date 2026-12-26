package com.xuan.service.site.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.page.PageQueryDTO;
import com.xuan.mapper.SkillMapper;
import com.xuan.service.site.ISkillService;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.PublicSkillVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 简历技能服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SkillServiceImpl implements ISkillService {

    private final SkillMapper skillMapper;

    /**
     * 分页查询简历站可展示的技能。
     *
     * @param queryDTO 分页参数
     * @return 技能分页结果
     */
    @Override
    public Page<PublicSkillVO> publicList(PageQueryDTO queryDTO) {
        // 1. 按展示顺序读取当前页，只查询公开字段。
        Page<PublicSkillVO> page = skillMapper.pagePublicSkills(
                new Page<>(queryDTO.getPage(), queryDTO.getPageSize()));

        // 2. 保留前端图标键，图片地址不合法时由页面使用默认图标。
        for (PublicSkillVO skill : page.getRecords()) {
            String icon = skill.getIcon();
            if (icon != null && !icon.matches("[a-zA-Z0-9_-]+")) {
                skill.setIcon(UrlUtil.publicImageUrl(icon));
            }
        }
        return page;
    }
}
