package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.FileRecordQueryDTO;
import xyz.xuan.pojo.entity.FileRecord;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.FilePreviewVO;
import xyz.xuan.pojo.vo.admin.FileRecordVO;

import java.util.List;
import java.util.Map;

/**
 * 文件上传、查询和删除服务
 */
public interface FileRecordService extends IService<FileRecord> {

    /**
     * 按业务入口指定的用途上传并登记图片
     *
     * @param file       上传图片
     * @param uploadEnum 上传用途
     * @param uploaderId 当前登录用户 ID
     * @param businessId 业务记录 ID，未知时为空
     * @return 对象键和预览地址
     * @throws BusinessException 图片无效、上传或登记失败
     */
    ImageUploadVO uploadImage(MultipartFile file, UploadEnum uploadEnum, Long uploaderId, Long businessId);

    /**
     * 核对表单新选图片的登记用途
     *
     * @param images 按上传用途指定的对象键
     * @return 全部图片均已登记且用途相符时返回 true
     */
    boolean hasImages(Map<UploadEnum, String> images);

    /**
     * 获取业务图片的临时访问地址
     *
     * @param objectKey 图片对象键
     * @return 签名地址，未设置或记录已删除时为空
     */
    String getImageUrl(String objectKey);

    /**
     * 批量获取仍有文件记录的图片访问地址
     *
     * @param objectKeys 图片对象键列表
     * @return 对象键对应的签名地址
     */
    Map<String, String> getImageUrls(List<String> objectKeys);

    /**
     * 按文件名、用途和时间分页查询上传记录
     *
     * @param fileRecordQueryDTO 分页和筛选条件
     * @return 文件分页结果
     */
    PageResult<FileRecordVO> getFileRecordPage(FileRecordQueryDTO fileRecordQueryDTO);

    /**
     * 按文件 ID 获取预览地址
     *
     * @param id 文件 ID
     * @return 文件预览信息
     * @throws BusinessException 文件记录或对象不存在
     */
    FilePreviewVO getFilePreview(Long id);

    /**
     * 逐项删除 OSS 对象和上传记录
     *
     * @param ids 文件 ID 列表
     * @throws BusinessException 存在删除失败的文件
     */
    void deleteFiles(List<Long> ids);
}
