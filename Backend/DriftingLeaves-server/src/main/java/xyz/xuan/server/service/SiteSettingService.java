package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.pojo.dto.admin.LogRetentionDTO;
import xyz.xuan.pojo.dto.admin.OwnerProfileDTO;
import xyz.xuan.pojo.dto.admin.SiteFeatureDTO;
import xyz.xuan.pojo.dto.admin.SiteProfileDTO;
import xyz.xuan.pojo.dto.admin.SiteReviewDTO;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.SiteSettingVO;
import xyz.xuan.pojo.vo.home.SiteVO;

/**
 * 站点和站长资料服务
 */
public interface SiteSettingService extends IService<SiteSetting> {

    /**
     * 读取当前网站设置，不加载站长资料或图片
     *
     * @return 站点设置
     */
    SiteSetting getCurrentSiteSetting();

    /**
     * 读取各组设置及图片预览地址
     *
     * @return 后台表单详情
     */
    SiteSettingVO getSiteSetting();

    /**
     * 读取首页和博客共用资料
     *
     * @return 公开资料及开放开关
     */
    SiteVO getPublicSite();

    /**
     * 编辑网站资料
     *
     * @param siteProfileDTO 网站资料表单
     */
    void updateSiteProfile(SiteProfileDTO siteProfileDTO);

    /**
     * 编辑站长资料
     *
     * @param ownerProfileDTO 站长资料表单
     */
    void updateOwnerProfile(OwnerProfileDTO ownerProfileDTO);

    /**
     * 设置开放开关
     *
     * @param siteFeatureDTO 开放开关表单
     */
    void updateSiteFeature(SiteFeatureDTO siteFeatureDTO);

    /**
     * 设置审核开关
     *
     * @param siteReviewDTO 审核开关表单
     */
    void updateSiteReview(SiteReviewDTO siteReviewDTO);

    /**
     * 设置登录日志和操作日志各自的保留天数
     *
     * @param logRetentionDTO 两类日志的保留设置
     */
    void updateLogRetention(LogRetentionDTO logRetentionDTO);

    /**
     * 读取登录日志保留天数
     *
     * @return 保留天数，站点未初始化时为空
     */
    Integer getLoginLogRetentionDays();

    /**
     * 读取操作日志保留天数
     *
     * @return 保留天数，站点未初始化时为空
     */
    Integer getOperationLogRetentionDays();

    /**
     * 上传网站或站长资料卡图片
     *
     * @param kind 图片用途
     * @param file 上传图片
     * @return 对象键和预览地址
     */
    ImageUploadVO uploadSiteImage(String kind, MultipartFile file);

    /**
     * 设置新移入回收站的文章保留天数
     *
     * @param articleTrashDays 保留天数，0 不自动清理
     */
    void updateArticleTrashDays(Integer articleTrashDays);
}
