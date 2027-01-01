package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.CategoryTagDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Tag;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;

import java.util.List;

/**
 * 文章标签管理服务
 */
public interface TagService extends IService<Tag> {

    /**
     * 分页查询后台标签
     *
     * @param tagQueryDTO 分页和筛选条件
     * @return 带关联文章数的标签分页结果
     */
    PageResult<CategoryTagVO> getTagPage(CategoryTagQueryDTO tagQueryDTO);

    /**
     * 查询后台标签详情
     *
     * @param tagId 标签 ID
     * @return 标签详情
     */
    CategoryTagVO getTagDetail(Long tagId);

    /**
     * 新增默认显示的标签
     *
     * @param tagDTO 标签表单
     * @return 新增标签的 ID
     */
    Long addTag(CategoryTagDTO tagDTO);

    /**
     * 编辑标签名称和别名
     *
     * @param tagId  标签 ID
     * @param tagDTO 标签表单
     */
    void updateTag(Long tagId, CategoryTagDTO tagDTO);

    /**
     * 调整指定标签的显示顺序
     *
     * @param items 标签排序项
     */
    void updateTagOrder(List<OrderItemDTO> items);

    /**
     * 批量设置标签的显示状态
     *
     * @param tagIds    标签 ID 列表
     * @param isVisible 0 隐藏，1 显示
     */
    void updateTagVisibility(List<Long> tagIds, Integer isVisible);

    /**
     * 解除文章关联并批量删除标签
     *
     * @param tagIds 标签 ID 列表
     */
    void deleteTags(List<Long> tagIds);
}
