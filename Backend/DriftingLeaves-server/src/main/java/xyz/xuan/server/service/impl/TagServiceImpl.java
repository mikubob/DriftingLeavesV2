package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.CategoryTagDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.ArticleTag;
import xyz.xuan.pojo.entity.Tag;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;
import xyz.xuan.server.mapper.ArticleTagMapper;
import xyz.xuan.server.mapper.TagMapper;
import xyz.xuan.server.service.TagService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 维护标签资料、显示顺序和文章关联
 */
@Service("tagService")
@RequiredArgsConstructor
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag> implements TagService {

    private final TagMapper tagMapper;
    private final ArticleTagMapper articleTagMapper;

    /**
     * 按名称、别名和显示状态筛选标签，同序按 ID 升序
     *
     * @param tagQueryDTO 分页和筛选条件
     * @return 标签分页结果
     */
    @Override
    public PageResult<CategoryTagVO> getTagPage(CategoryTagQueryDTO tagQueryDTO) {
        Page<CategoryTagVO> page = new Page<>(tagQueryDTO.getPageNum(), tagQueryDTO.getPageSize());
        Page<CategoryTagVO> tags = tagMapper.selectTagPage(page, tagQueryDTO);
        return PageResult.from(tags);
    }

    /**
     * 读取标签详情和关联文章数，包含隐藏项
     *
     * @param tagId 标签 ID
     * @return 标签详情
     * @throws BusinessException 标签不存在
     */
    @Override
    public CategoryTagVO getTagDetail(Long tagId) {
        CategoryTagVO tag = tagMapper.selectTagDetail(tagId);
        if (tag == null) {
            throw new BusinessException(404, MessageConstants.TAG_NOT_FOUND);
        }
        return tag;
    }

    /**
     * 新增标签，使用默认显示状态和顺序
     *
     * @param tagDTO 标签表单
     * @return 新增标签的 ID
     * @throws BusinessException 名称或别名重复，或保存失败
     */
    @Override
    public Long addTag(CategoryTagDTO tagDTO) {
        Tag tag = BeanUtil.copyProperties(tagDTO, Tag.class);
        tag.setTagName(tagDTO.getName().strip());
        try {
            boolean saved = save(tag);
            if (!saved) {
                throw new BusinessException(500, "标签保存失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, "标签名称或别名重复");
        }
        return tag.getId();
    }

    /**
     * 只更新名称和别名，保留排序和显示状态
     *
     * @param tagId  标签 ID
     * @param tagDTO 标签表单
     * @throws BusinessException 标签不存在或名称、别名重复
     */
    @Override
    public void updateTag(Long tagId, CategoryTagDTO tagDTO) {
        Tag tag = BeanUtil.copyProperties(tagDTO, Tag.class);
        tag.setId(tagId);
        tag.setTagName(tagDTO.getName().strip());
        try {
            boolean updated = updateById(tag);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.TAG_NOT_FOUND);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(409, "标签名称或别名重复");
        }
    }

    /**
     * 仅调整提交的排序项，任一标签不存在时整批回滚
     *
     * @param items 标签排序项
     * @throws BusinessException 标签不存在
     */
    @Override
    @Transactional
    public void updateTagOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            Tag tag = BeanUtil.copyProperties(item, Tag.class);
            boolean updated = updateById(tag);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.TAG_NOT_FOUND);
            }
        }
    }

    /**
     * 按去重后的 ID 批量显隐，更新数量不足时整批回滚
     *
     * @param tagIds    标签 ID 列表
     * @param isVisible 0 隐藏，1 显示
     * @throws BusinessException 标签不存在
     */
    @Override
    @Transactional
    public void updateTagVisibility(List<Long> tagIds, Integer isVisible) {
        Set<Long> uniqueIds = new LinkedHashSet<>(tagIds);
        Tag tag = Tag.builder().isVisible(isVisible).build();
        int updated = tagMapper.update(tag, Wrappers.<Tag>lambdaUpdate()
                .in(Tag::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.TAG_NOT_FOUND);
        }
    }

    /**
     * 解除指定标签与所有文章的关联，再删除标签，保留文章及其他标签
     *
     * @param tagIds 标签 ID 列表
     */
    @Override
    @Transactional
    public void deleteTags(List<Long> tagIds) {
        Set<Long> uniqueIds = new LinkedHashSet<>(tagIds);
        articleTagMapper.delete(Wrappers.<ArticleTag>lambdaQuery()
                .in(ArticleTag::getTagId, uniqueIds));
        removeByIds(uniqueIds);
    }
}
