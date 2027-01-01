package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.admin.SocialLinkDTO;
import xyz.xuan.pojo.dto.admin.SocialLinkQueryDTO;
import xyz.xuan.pojo.entity.SocialLink;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.SocialLinkVO;
import xyz.xuan.pojo.vo.home.PublicSocialLinkVO;

import java.util.List;

/**
 * 站长社交链接管理和公开展示
 */
public interface SocialLinkService extends IService<SocialLink> {

    /**
     * 分页查询后台社交链接
     *
     * @param socialLinkQueryDTO 分页和筛选条件
     * @return 包含图片预览地址的分页结果
     */
    PageResult<SocialLinkVO> getSocialLinkPage(SocialLinkQueryDTO socialLinkQueryDTO);

    /**
     * 查询后台社交链接详情
     *
     * @param socialLinkId 社交链接 ID
     * @return 链接资料和预览地址
     */
    SocialLinkVO getSocialLinkDetail(Long socialLinkId);

    /**
     * 获取三端共用的公开联系方式
     *
     * @return 按展示顺序排列的可见链接
     */
    List<PublicSocialLinkVO> getPublicSocialLinks();

    /**
     * 新增默认显示的社交链接
     *
     * @param socialLinkDTO 链接表单
     * @return 新增链接的 ID
     */
    Long addSocialLink(SocialLinkDTO socialLinkDTO);

    /**
     * 编辑链接名称、图标和动作
     *
     * @param socialLinkId  社交链接 ID
     * @param socialLinkDTO 链接表单
     */
    void updateSocialLink(Long socialLinkId, SocialLinkDTO socialLinkDTO);

    /**
     * 调整指定链接的展示顺序
     *
     * @param items 链接排序项
     */
    void updateSocialLinkOrder(List<OrderItemDTO> items);

    /**
     * 统一设置指定链接的显示状态
     *
     * @param socialLinkIds 社交链接 ID 列表
     * @param isVisible     0 隐藏，1 显示
     */
    void updateSocialLinkVisibility(List<Long> socialLinkIds, Integer isVisible);

    /**
     * 批量删除社交链接
     *
     * @param socialLinkIds 社交链接 ID 列表
     */
    void deleteSocialLinks(List<Long> socialLinkIds);

    /**
     * 上传社交图标或二维码
     *
     * @param kind 图片用途，ICON 图标，QR 二维码
     * @param file 单张图片
     * @return 图片对象键和预览地址
     */
    ImageUploadVO uploadSocialLinkImage(String kind, MultipartFile file);
}
