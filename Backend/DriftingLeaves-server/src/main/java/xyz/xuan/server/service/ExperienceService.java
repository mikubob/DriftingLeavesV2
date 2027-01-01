package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.ExperienceDTO;
import xyz.xuan.pojo.dto.admin.ExperienceQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Experience;
import xyz.xuan.pojo.vo.admin.ExperienceDetailVO;
import xyz.xuan.pojo.vo.admin.ExperienceListVO;
import xyz.xuan.pojo.vo.cv.PublicExperienceTypeVO;

import java.util.List;

/**
 * 经历管理和公开展示
 */
public interface ExperienceService extends IService<Experience> {

    /**
     * 分页查询后台经历
     *
     * @param experienceQueryDTO 分页和筛选条件
     * @return 包含图片预览地址的分页结果
     */
    PageResult<ExperienceListVO> getExperiencePage(ExperienceQueryDTO experienceQueryDTO);

    /**
     * 查询后台经历详情
     *
     * @param experienceId 经历 ID
     * @return 经历资料和预览地址
     */
    ExperienceDetailVO getExperienceDetail(Long experienceId);

    /**
     * 按类型查询简历公开经历
     *
     * @return 按展示顺序排列的可见经历
     */
    List<PublicExperienceTypeVO> getPublicExperiences();

    /**
     * 新增默认显示的经历
     *
     * @param experienceDTO 经历表单
     * @return 新增经历的 ID
     */
    Long addExperience(ExperienceDTO experienceDTO);

    /**
     * 编辑经历资料和所属类型
     *
     * @param experienceId  经历 ID
     * @param experienceDTO 经历表单
     */
    void updateExperience(Long experienceId, ExperienceDTO experienceDTO);

    /**
     * 调整指定经历的展示顺序
     *
     * @param items 经历排序项
     */
    void updateExperienceOrder(List<OrderItemDTO> items);

    /**
     * 统一设置指定经历的显示状态
     *
     * @param experienceIds 经历 ID 列表
     * @param isVisible     0 隐藏，1 显示
     */
    void updateExperienceVisibility(List<Long> experienceIds, Integer isVisible);

    /**
     * 批量删除经历
     *
     * @param experienceIds 经历 ID 列表
     */
    void deleteExperiences(List<Long> experienceIds);
}
