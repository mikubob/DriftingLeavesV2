package com.xuan.service.site;

import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.site.SocialDTO;
import com.xuan.vo.site.SocialVO;

import java.util.List;

/**
 * 社交链接服务接口。
 */
public interface ISocialService {

    /**
     * 查询后台社交链接。
     *
     * @param socialLinkQueryDTO 社交链接筛选条件
     * @return 未筛选时包含隐藏项的完整列表
     */
    List<SocialVO> listSocialLinks(CatalogQueryDTO socialLinkQueryDTO);

    /**
     * 新增社交链接。
     *
     * @param socialDTO 社交链接表单
     * @return 含新 ID 的社交链接
     */
    SocialVO addSocialLink(SocialDTO socialDTO);

    /**
     * 编辑社交链接。
     *
     * @param socialId 社交链接 ID
     * @param socialDTO 社交链接表单
     * @return 编辑后的社交链接
     */
    SocialVO updateSocialLink(Long socialId, SocialDTO socialDTO);

    /**
     * 批量显示或隐藏社交链接，跳过状态相同的记录。任一目标缺失时整批回滚。
     *
     * @param socialIds 非空且互不重复的社交链接 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    void batchUpdateSocialLinkStatus(List<Long> socialIds, Integer status);

    /**
     * 提交全部社交链接的 ID，每项恰好一次。即使顺序不变也从 0 重新编号。
     *
     * @param socialIds 按目标顺序排列的所有社交链接 ID
     */
    void updateSocialLinkOrder(List<Long> socialIds);

    /**
     * 批量删除社交链接，任一目标缺失时整批回滚。
     *
     * @param socialIds 所选社交链接 ID 列表
     */
    void batchDeleteSocialLinks(List<Long> socialIds);
}
