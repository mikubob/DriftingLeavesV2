package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.FriendLinkGroup;
import xyz.xuan.pojo.vo.admin.FriendLinkGroupVO;

import java.util.List;

/**
 * 友链分组服务
 */
public interface FriendLinkGroupService extends IService<FriendLinkGroup> {

    /**
     * 查询全部友链分组
     *
     * @return 按显示顺序排列的分组列表
     */
    List<FriendLinkGroupVO> getFriendLinkGroups();

    /**
     * 新增友链分组
     *
     * @param name 分组名称
     * @return 新增分组的 ID
     */
    Long addFriendLinkGroup(String name);

    /**
     * 修改友链分组名称
     *
     * @param friendLinkGroupId 分组 ID
     * @param name              分组名称
     */
    void updateFriendLinkGroup(Long friendLinkGroupId, String name);

    /**
     * 调整指定友链分组的显示顺序
     *
     * @param items 分组排序项
     */
    void updateFriendLinkGroupOrder(List<OrderItemDTO> items);

    /**
     * 批量删除分组并将原有友链移到未分组
     *
     * @param friendLinkGroupIds 分组 ID 列表
     */
    void deleteFriendLinkGroups(List<Long> friendLinkGroupIds);
}
