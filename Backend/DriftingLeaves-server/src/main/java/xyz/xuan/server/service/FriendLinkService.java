package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.FriendLinkDTO;
import xyz.xuan.pojo.dto.admin.FriendLinkQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.blog.FriendLinkApplyDTO;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.vo.admin.FriendLinkDetailVO;
import xyz.xuan.pojo.vo.admin.FriendLinkListVO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkGroupVO;

import java.util.List;

/**
 * 友链管理和公开展示
 */
public interface FriendLinkService extends IService<FriendLink> {

    /**
     * 分页查询后台友链
     *
     * @param friendLinkQueryDTO 分页和筛选条件
     * @return 包含图片预览地址的分页结果
     */
    PageResult<FriendLinkListVO> getFriendLinkPage(FriendLinkQueryDTO friendLinkQueryDTO);

    /**
     * 查询后台友链详情
     *
     * @param friendLinkId 友链 ID
     * @return 友链资料和预览地址
     */
    FriendLinkDetailVO getFriendLinkDetail(Long friendLinkId);

    /**
     * 按分组查询博客公开友链
     *
     * @return 按展示顺序排列的可见友链
     */
    List<PublicFriendLinkGroupVO> getPublicFriendLinks();

    /**
     * 新增默认显示的友链
     *
     * @param friendLinkDTO 友链表单
     * @return 新增友链的 ID
     */
    Long addFriendLink(FriendLinkDTO friendLinkDTO);

    /**
     * 编辑友链资料和所属分组
     *
     * @param friendLinkId  友链 ID
     * @param friendLinkDTO 友链表单
     */
    void updateFriendLink(Long friendLinkId, FriendLinkDTO friendLinkDTO);

    /**
     * 调整指定友链的展示顺序
     *
     * @param items 友链排序项
     */
    void updateFriendLinkOrder(List<OrderItemDTO> items);

    /**
     * 统一设置指定友链的显示状态
     *
     * @param friendLinkIds 友链 ID 列表
     * @param isVisible     0 隐藏，1 显示
     */
    void updateFriendLinkVisibility(List<Long> friendLinkIds, Integer isVisible);

    /**
     * 批量删除友链
     *
     * @param friendLinkIds 友链 ID 列表
     */
    void deleteFriendLinks(List<Long> friendLinkIds);

    /**
     * 提交当前博客账号的友链申请
     *
     * @param friendLinkApplyDTO 网站资料
     * @return 待审友链 ID
     */
    Long applyFriendLink(FriendLinkApplyDTO friendLinkApplyDTO);

    /**
     * 批量通过待审申请并分组
     *
     * @param friendLinkIds 申请 ID 列表
     * @param groupId       分组 ID，空表示未分组
     */
    void approveFriendLinks(List<Long> friendLinkIds, Long groupId);
}
