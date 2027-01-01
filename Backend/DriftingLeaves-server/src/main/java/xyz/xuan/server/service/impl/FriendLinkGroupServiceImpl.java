package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.entity.FriendLinkGroup;
import xyz.xuan.pojo.vo.admin.FriendLinkGroupVO;
import xyz.xuan.server.mapper.FriendLinkGroupMapper;
import xyz.xuan.server.mapper.FriendLinkMapper;
import xyz.xuan.server.service.FriendLinkGroupService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 维护友链分组名称、显示顺序和友链关联
 */
@Service("friendLinkGroupService")
@RequiredArgsConstructor
public class FriendLinkGroupServiceImpl extends ServiceImpl<FriendLinkGroupMapper, FriendLinkGroup> implements FriendLinkGroupService {

    private final FriendLinkMapper friendLinkMapper;

    /**
     * 按显示顺序和 ID 升序查询全部分组
     *
     * @return 友链分组列表
     */
    @Override
    public List<FriendLinkGroupVO> getFriendLinkGroups() {
        List<FriendLinkGroup> friendLinkGroups = lambdaQuery()
                .orderByAsc(FriendLinkGroup::getOrderNum, FriendLinkGroup::getId)
                .list();
        return BeanUtil.copyToList(friendLinkGroups, FriendLinkGroupVO.class);
    }

    /**
     * 新增分组，使用数据库默认顺序
     *
     * @param name 分组名称
     * @return 新增分组的 ID
     * @throws BusinessException 名称重复或保存失败
     */
    @Override
    public Long addFriendLinkGroup(String name) {
        FriendLinkGroup friendLinkGroup = FriendLinkGroup.builder().name(name.strip()).build();
        try {
            boolean saved = save(friendLinkGroup);
            if (!saved) {
                throw new BusinessException(500, "友链分组保存失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.FRIEND_LINK_GROUP_NAME_CONFLICT);
        }
        return friendLinkGroup.getId();
    }

    /**
     * 只修改分组名称，保留顺序和友链关联
     *
     * @param friendLinkGroupId 分组 ID
     * @param name              分组名称
     * @throws BusinessException 分组不存在或名称重复
     */
    @Override
    public void updateFriendLinkGroup(Long friendLinkGroupId, String name) {
        FriendLinkGroup friendLinkGroup = FriendLinkGroup.builder()
                .id(friendLinkGroupId)
                .name(name.strip())
                .build();
        try {
            boolean updated = updateById(friendLinkGroup);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.FRIEND_LINK_GROUP_NOT_FOUND);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, MessageConstants.FRIEND_LINK_GROUP_NAME_CONFLICT);
        }
    }

    /**
     * 仅调整提交的排序项，任一分组不存在时整批回滚
     *
     * @param items 分组排序项
     * @throws BusinessException 分组不存在
     */
    @Override
    @Transactional
    public void updateFriendLinkGroupOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            FriendLinkGroup friendLinkGroup = BeanUtil.copyProperties(item, FriendLinkGroup.class);
            boolean updated = updateById(friendLinkGroup);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.FRIEND_LINK_GROUP_NOT_FOUND);
            }
        }
    }

    /**
     * 将所选分组中的全部友链设为未分组，再批量删除分组
     *
     * @param friendLinkGroupIds 分组 ID 列表
     */
    @Override
    @Transactional
    public void deleteFriendLinkGroups(List<Long> friendLinkGroupIds) {
        Set<Long> uniqueIds = new LinkedHashSet<>(friendLinkGroupIds);
        friendLinkMapper.update(null, Wrappers.<FriendLink>lambdaUpdate()
                .set(FriendLink::getGroupId, null)
                .in(FriendLink::getGroupId, uniqueIds));
        removeByIds(uniqueIds);
    }
}
