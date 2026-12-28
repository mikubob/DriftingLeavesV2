package com.xuan.service.site;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.site.AdminLinkDTO;
import com.xuan.dto.site.LinkQueryDTO;
import com.xuan.entity.site.BlogFriendLink;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.AdminLinkVO;

import java.util.List;

/**
 * 友链服务接口。
 */
public interface IFriendLinkService extends IService<BlogFriendLink> {

    /**
     * 查询后台友链。
     *
     * @param queryDTO 友链筛选条件和分页参数
     * @return 按展示顺序排列的当前页
     */
    Page<AdminLinkVO> list(LinkQueryDTO queryDTO);

    /**
     * 新增友链。
     *
     * @param form 友链表单
     * @return 含新 ID 的友链
     */
    AdminLinkVO create(AdminLinkDTO form);

    /**
     * 编辑友链，省略申请人时保留绑定。
     *
     * @param linkId 友链 ID
     * @param form 友链表单
     * @return 编辑后的友链
     */
    AdminLinkVO update(Long linkId, AdminLinkDTO form);

    /**
     * 批量修改友链状态。
     *
     * @param ids 所选记录 ID 列表
     * @param status 目标状态
     */
    void changeStatus(List<Long> ids, Integer status);

    /**
     * 查询友链完整顺序。
     *
     * @return 包含所有状态的排序列表
     */
    List<OrderItemVO> order();

    /**
     * 保存友链完整顺序。
     *
     * @param ids 全部记录的目标顺序
     */
    void reorder(List<Long> ids);

    /**
     * 批量删除友链。
     *
     * @param ids 所选友链 ID 列表
     */
    void delete(List<Long> ids);
}
