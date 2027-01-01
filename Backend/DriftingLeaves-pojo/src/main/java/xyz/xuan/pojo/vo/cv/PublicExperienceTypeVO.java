package xyz.xuan.pojo.vo.cv;

import lombok.Data;

import java.util.List;

/**
 * 简历中有可见经历的类型
 */
@Data
public class PublicExperienceTypeVO {

    // 经历类型 ID
    private Long typeId;

    // 经历类型名称
    private String typeName;

    // 按显示顺序排列的可见经历
    private List<PublicExperienceVO> experiences;
}
