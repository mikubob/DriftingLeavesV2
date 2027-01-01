package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.ResponseHeaderOverrides;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.FileUtils;
import xyz.xuan.pojo.dto.admin.FileRecordQueryDTO;
import xyz.xuan.pojo.entity.FileRecord;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.FilePreviewVO;
import xyz.xuan.pojo.vo.admin.FileRecordVO;
import xyz.xuan.server.mapper.FileRecordMapper;
import xyz.xuan.server.properties.OssProperties;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.utils.ImageUtils;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * OSS 图片存储和文件记录管理
 */
@Slf4j
@Service("fileRecordService")
@RequiredArgsConstructor
public class FileRecordServiceImpl extends ServiceImpl<FileRecordMapper, FileRecord> implements FileRecordService {

    private final ImageUtils imageUtils;
    private final ObjectProvider<OSS> ossClient;
    private final OssProperties ossProperties;
    private final Clock clock;

    /**
     * 校验图片并登记上传来源，业务事务回滚时清理新对象
     *
     * @param file       上传图片
     * @param uploadEnum 上传用途及对应目录
     * @param uploaderId 实际上传人 ID
     * @param businessId 业务记录 ID，未知时为空
     * @return 对象键和预览地址
     * @throws BusinessException 图片无效、上传或登记失败
     */
    @Override
    @Transactional
    public ImageUploadVO uploadImage(MultipartFile file, UploadEnum uploadEnum, Long uploaderId, Long businessId) {
        ImageUtils.ImageInfo image = imageUtils.validateUploadedImage(file);
        String storedName = FileUtils.generateStoredName(image.getExtension());
        String objectKey = uploadEnum.getDirectory() + "/" + storedName;
        FileRecord fileRecord = FileRecord.builder()
                .objectKey(objectKey)
                .originalName(image.getOriginalName())
                .storedName(storedName)
                .mimeType(image.getMimeType())
                .sizeBytes(file.getSize())
                .purpose(uploadEnum.name())
                .businessId(businessId)
                .uploaderId(uploaderId)
                .build();

        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(file.getSize());
        metadata.setContentType(image.getMimeType());
        metadata.setCacheControl("no-store");
        metadata.setObjectAcl(CannedAccessControlList.Private);
        String bucket = ossProperties.getBucket();
        OSS client = ossClient.getObject();
        try (InputStream input = file.getInputStream()) {
            client.putObject(bucket, objectKey, input, metadata);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /**
                 * 登记或关联业务失败时删除已上传的图片
                 *
                 * @param status 事务完成状态
                 */
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_ROLLED_BACK) {
                        return;
                    }
                    try {
                        client.deleteObject(bucket, objectKey);
                    } catch (RuntimeException exception) {
                        log.error("回滚清理图片失败 {} {}", objectKey, exception.getClass().getSimpleName());
                    }
                }
            });
        } catch (IOException | RuntimeException exception) {
            throw new BusinessException(500, "图片上传失败");
        }

        try {
            boolean saved = save(fileRecord);
            if (!saved) {
                throw new BusinessException(500, "文件登记失败");
            }
        } catch (DataAccessException exception) {
            throw new BusinessException(500, "文件登记失败");
        }
        return new ImageUploadVO(objectKey, signImageUrl(objectKey));
    }

    /**
     * 批量查询文件登记记录，逐项核对对象键和用途
     *
     * @param images 按上传用途指定的对象键
     * @return 无新图片或所有引用均有效时返回 true
     */
    @Override
    public boolean hasImages(Map<UploadEnum, String> images) {
        if (images.isEmpty()) {
            return true;
        }
        List<FileRecord> records = lambdaQuery()
                .select(FileRecord::getObjectKey, FileRecord::getPurpose)
                .in(FileRecord::getObjectKey, images.values())
                .list();
        Map<String, String> purposeByKey = records.stream()
                .collect(Collectors.toMap(FileRecord::getObjectKey, FileRecord::getPurpose));
        for (Map.Entry<UploadEnum, String> image : images.entrySet()) {
            String purpose = purposeByKey.get(image.getValue());
            if (!image.getKey().name().equals(purpose)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 业务记录保留原对象键，文件删除后不再签发访问地址
     *
     * @param objectKey 图片对象键
     * @return 图片签名地址，未设置或记录已删除时为空
     */
    @Override
    public String getImageUrl(String objectKey) {
        if (objectKey == null) {
            return null;
        }
        Map<String, String> imageUrls = getImageUrls(List.of(objectKey));
        return imageUrls.get(objectKey);
    }

    /**
     * 一次查询图片登记记录，每个对象只签名一次
     *
     * @param objectKeys 图片对象键列表
     * @return 已登记图片的对象键和签名地址
     */
    @Override
    public Map<String, String> getImageUrls(List<String> objectKeys) {
        if (objectKeys.isEmpty()) {
            return Map.of();
        }
        List<FileRecord> images = lambdaQuery()
                .select(FileRecord::getObjectKey)
                .in(FileRecord::getObjectKey, objectKeys)
                .list();
        return images.stream()
                .map(FileRecord::getObjectKey)
                .collect(Collectors.toMap(objectKey -> objectKey, this::signImageUrl));
    }

    /**
     * 生成一小时有效且禁止缓存的图片访问地址
     *
     * @param objectKey 图片对象键
     * @return OSS 签名地址
     */
    private String signImageUrl(String objectKey) {
        ResponseHeaderOverrides responseHeaders = new ResponseHeaderOverrides();
        responseHeaders.setCacheControl("no-store");
        GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(ossProperties.getBucket(), objectKey);
        request.setExpiration(Date.from(clock.instant().plus(1, ChronoUnit.HOURS)));
        request.setResponseHeaders(responseHeaders);
        return ossClient.getObject().generatePresignedUrl(request).toString();
    }

    /**
     * 按上传时间和文件 ID 倒序查询，结束时间不计入范围
     *
     * @param fileRecordQueryDTO 分页和筛选条件
     * @return 不含对象键和预览地址的文件列表
     */
    @Override
    public PageResult<FileRecordVO> getFileRecordPage(FileRecordQueryDTO fileRecordQueryDTO) {
        String keyword = fileRecordQueryDTO.getLikeKeyword();
        String purpose = fileRecordQueryDTO.getPurpose();
        LocalDateTime startTime = fileRecordQueryDTO.getStartTime();
        LocalDateTime endTime = fileRecordQueryDTO.getEndTime();

        Page<FileRecord> page = new Page<>(fileRecordQueryDTO.getPageNum(), fileRecordQueryDTO.getPageSize());
        lambdaQuery()
                .and(StrUtil.isNotEmpty(keyword), condition -> condition
                        .like(FileRecord::getOriginalName, keyword)
                        .or()
                        .like(FileRecord::getStoredName, keyword))
                .eq(StrUtil.isNotEmpty(purpose), FileRecord::getPurpose, purpose)
                .ge(startTime != null, FileRecord::getCreateTime, startTime)
                .lt(endTime != null, FileRecord::getCreateTime, endTime)
                .orderByDesc(FileRecord::getCreateTime, FileRecord::getId)
                .page(page);
        List<FileRecordVO> rows = BeanUtil.copyToList(page.getRecords(), FileRecordVO.class);
        return new PageResult<>(page.getTotal(), rows);
    }

    /**
     * 确认文件记录和 OSS 对象存在后生成预览地址
     *
     * @param id 文件 ID
     * @return 文件预览信息
     * @throws BusinessException 文件记录或对象不存在
     */
    @Override
    public FilePreviewVO getFilePreview(Long id) {
        FileRecord fileRecord = getById(id);
        if (fileRecord == null) {
            throw new BusinessException(404, "文件不存在");
        }
        String objectKey = fileRecord.getObjectKey();
        boolean objectExists = ossClient.getObject().doesObjectExist(ossProperties.getBucket(), objectKey);
        if (!objectExists) {
            throw new BusinessException(404, "文件不存在");
        }
        return new FilePreviewVO(signImageUrl(objectKey));
    }

    /**
     * 逐项删除，保留失败记录供重试，已删除的文件不回滚
     *
     * @param ids 文件 ID 列表
     * @throws BusinessException 存在删除失败的文件
     */
    @Override
    public void deleteFiles(List<Long> ids) {
        boolean hasFailures = false;
        for (Long id : new LinkedHashSet<>(ids)) {
            try {
                FileRecord fileRecord = getById(id);
                if (fileRecord == null) {
                    continue;
                }
                // OSS 删除不存在的对象也视为成功
                ossClient.getObject().deleteObject(ossProperties.getBucket(), fileRecord.getObjectKey());
                removeById(id);
            } catch (RuntimeException exception) {
                log.error("删除文件失败 {} {}", id, exception.getClass().getSimpleName());
                hasFailures = true;
            }
        }
        if (hasFailures) {
            throw new BusinessException(500, "部分文件删除失败，请重试");
        }
    }
}
