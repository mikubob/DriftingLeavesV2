package xyz.xuan.pojo.vo.cv;

import lombok.Data;

import java.util.List;

/**
 * 简历中有可见技能的分组
 */
@Data
public class PublicSkillGroupVO {

    // 技能分组 ID
    private Long groupId;

    // 技能分组名称
    private String groupName;

    // 按显示顺序排列的可见技能
    private List<PublicSkillVO> skills;
}
