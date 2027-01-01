package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.vo.admin.FriendLinkDetailVO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkGroupVO;

import java.util.List;

/**
 * 友链及其分组、申请人资料查询
 */
public interface FriendLinkMapper extends BaseMapper<FriendLink> {

    /**
     * 按分组和组内顺序查询公开友链
     *
     * @return 有公开友链的分组
     */
    List<PublicFriendLinkGroupVO> selectPublicFriendLinks();

    /**
     * 查询友链及申请人当前已验证的邮箱
     *
     * @param friendLinkId 友链 ID
     * @return 友链详情，记录不存在时为空
     */
    FriendLinkDetailVO selectFriendLinkDetail(@Param("friendLinkId") Long friendLinkId);
}
