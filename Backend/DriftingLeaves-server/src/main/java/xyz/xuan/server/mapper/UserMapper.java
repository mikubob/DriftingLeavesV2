package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.admin.UserQueryDTO;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.vo.admin.UserVO;

import java.util.List;

/**
 * 用户映射
 */
public interface UserMapper extends BaseMapper<User> {

    /**
     * 按账号资料、状态和角色关联查询用户
     *
     * @param page         分页参数
     * @param userQueryDTO 用户筛选条件
     * @return 用户分页结果
     */
    Page<UserVO> selectUserPage(Page<UserVO> page, @Param("query") UserQueryDTO userQueryDTO);

    /**
     * 检查待删除用户是否仍有文章、评论或留言
     *
     * @param userIds 待删除的用户 ID 列表
     * @return 任一用户仍有内容时返回 true
     */
    boolean existsUserContent(@Param("userIds") List<Long> userIds);
}
