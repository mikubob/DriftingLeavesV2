package com.xuan.service.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.site.AdminLinkDTO;
import com.xuan.dto.site.LinkQueryDTO;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.AdminLinkVO;

import java.util.List;

/**
 * 友链服务接口。
 */
public interface IFriendLinkService {

    /**
     * 查询后台友链。
     *
     * @param linkQueryDTO 友链筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    Page<AdminLinkVO> pageFriendLinks(LinkQueryDTO linkQueryDTO);

    /**
     * 新增友链。
     *
     * @param adminLinkDTO 友链表单
     * @return 含新 ID 的友链
     */
    AdminLinkVO addFriendLink(AdminLinkDTO adminLinkDTO);

    /**
     * 编辑友链，省略申请人时保留绑定。
     *
     * @param linkId 友链 ID
     * @param adminLinkDTO 友链表单
     * @return 编辑后的友链
     */
    AdminLinkVO updateFriendLink(Long linkId, AdminLinkDTO adminLinkDTO);

    /**
     * 批量审核友链，允许重新设为待审。下架时保留申请人绑定和原来源。
     *
     * @param linkIds 非空且互不重复的友链 ID 列表
     * @param status 目标状态，0 待审、1 展示、2 驳回或下架
     */
    void batchUpdateFriendLinkStatus(List<Long> linkIds, Integer status);

    /**
     * 查询友链完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    List<OrderItemVO> getFriendLinkOrder();

    /**
     * 提交全部友链的 ID，每项恰好一次。即使顺序不变也从 0 重新编号。
     *
     * @param linkIds 按目标顺序排列的所有友链 ID
     */
    void updateFriendLinkOrder(List<Long> linkIds);

    /**
     * 批量删除友链，任一目标缺失时整批回滚。
     *
     * @param linkIds 所选友链 ID 列表
     */
    void batchDeleteFriendLinks(List<Long> linkIds);
}
