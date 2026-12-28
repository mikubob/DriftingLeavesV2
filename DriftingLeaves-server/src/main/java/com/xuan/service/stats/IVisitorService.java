package com.xuan.service.stats;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.stats.VisitorQueryDTO;
import com.xuan.vo.stats.VisitorVO;

import java.util.List;

/**
 * 管理端访客服务。
 */
public interface IVisitorService {

    /**
     * 按全站查询权限分页读取访客。
     *
     * @param visitorQueryDTO 访客筛选和分页参数
     * @return 最新访问在前，无匹配时返回空页
     */
    Page<VisitorVO> pageVisitors(VisitorQueryDTO visitorQueryDTO);

    /**
     * 只删除未封禁或封禁已到期的访客。仍有有效封禁时整批拒绝，删除成功后保留浏览明细。
     *
     * @param visitorIds 互不重复的访客 ID 列表
     */
    void batchDeleteVisitors(List<Long> visitorIds);
}
