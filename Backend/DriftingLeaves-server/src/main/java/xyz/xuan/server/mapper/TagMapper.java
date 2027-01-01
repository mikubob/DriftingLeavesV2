package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.entity.Tag;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;

/**
 * 文章标签映射
 */
public interface TagMapper extends BaseMapper<Tag> {

    /**
     * 分页查询标签和关联文章数
     *
     * @param page        分页参数
     * @param tagQueryDTO 筛选条件
     * @return 标签分页结果
     */
    Page<CategoryTagVO> selectTagPage(Page<CategoryTagVO> page,
                                      @Param("query") CategoryTagQueryDTO tagQueryDTO);

    /**
     * 查询标签详情和关联文章数
     *
     * @param tagId 标签 ID
     * @return 标签详情，不存在时为空
     */
    CategoryTagVO selectTagDetail(@Param("tagId") Long tagId);
}
