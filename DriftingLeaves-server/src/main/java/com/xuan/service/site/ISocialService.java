package com.xuan.service.site;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.site.SocialDTO;
import com.xuan.entity.site.HomeSocialLink;
import com.xuan.vo.site.SocialVO;

import java.util.List;

/**
 * 社交链接服务接口。
 */
public interface ISocialService extends IService<HomeSocialLink> {

    /**
     * 查询后台社交链接。
     *
     * @param queryDTO 社交链接筛选条件
     * @return 未筛选时包含隐藏项的完整列表
     */
    List<SocialVO> list(CatalogQueryDTO queryDTO);

    /**
     * 新增社交链接。
     *
     * @param form 社交链接表单
     * @return 含新 ID 的社交链接
     */
    SocialVO create(SocialDTO form);

    /**
     * 编辑社交链接。
     *
     * @param socialId 社交链接 ID
     * @param form 社交链接表单
     * @return 编辑后的社交链接
     */
    SocialVO update(Long socialId, SocialDTO form);

    /**
     * 批量修改社交链接状态。
     *
     * @param ids 所选记录 ID 列表
     * @param status 目标状态
     */
    void changeStatus(List<Long> ids, Integer status);

    /**
     * 保存社交链接完整顺序。
     *
     * @param ids 全部记录的目标顺序
     */
    void reorder(List<Long> ids);

    /**
     * 批量删除社交链接。
     *
     * @param ids 所选社交链接 ID 列表
     */
    void delete(List<Long> ids);
}
