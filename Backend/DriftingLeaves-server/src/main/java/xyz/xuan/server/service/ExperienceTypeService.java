package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.ExperienceType;
import xyz.xuan.pojo.vo.admin.ExperienceTypeVO;

import java.util.List;

/**
 * 经历类型服务
 */
public interface ExperienceTypeService extends IService<ExperienceType> {

    /**
     * 查询全部经历类型
     *
     * @return 按显示顺序排列的类型列表
     */
    List<ExperienceTypeVO> getExperienceTypes();

    /**
     * 新增经历类型
     *
     * @param name 类型名称
     * @return 新增类型的 ID
     */
    Long addExperienceType(String name);

    /**
     * 修改经历类型名称
     *
     * @param experienceTypeId 类型 ID
     * @param name             类型名称
     */
    void updateExperienceType(Long experienceTypeId, String name);

    /**
     * 调整指定经历类型的显示顺序
     *
     * @param items 类型排序项
     */
    void updateExperienceTypeOrder(List<OrderItemDTO> items);

    /**
     * 批量删除没有关联经历的类型
     *
     * @param experienceTypeIds 类型 ID 列表
     */
    void deleteExperienceTypes(List<Long> experienceTypeIds);
}
