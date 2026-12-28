package com.xuan.service.media;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.media.FileQueryDTO;
import com.xuan.dto.media.FileUploadDTO;
import com.xuan.vo.media.BatchFileResultsVO;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 后台文件库服务。
 */
public interface IFileService {

    /**
     * 按当前账号可查询的上传者范围分页。
     *
     * @param fileQueryDTO 文件筛选和分页参数
     * @return 不含文件内容的分页结果
     */
    IPage<FileVO> pageFiles(FileQueryDTO fileQueryDTO);

    /**
     * 查询范围内的文件和已有音频解析结果。
     *
     * @param fileId 文件 ID
     * @return 文件详情，不在范围内时按不存在处理
     */
    FileDetailVO getFileById(Long fileId);

    /**
     * 校验并保存当前账号上传的单个文件。
     *
     * @param file 上传的文件
     * @param uploadDTO 文件用途和公开标记
     * @return 保存后的文件信息
     */
    FileVO uploadFile(MultipartFile file, FileUploadDTO uploadDTO);

    /**
     * 检查展示图地址，站内图片必须公开且在允许的查询范围内。
     *
     * @param url 展示图地址，清空展示图时为 null
     */
    void checkPublicImage(String url);

    /**
     * 整批核对权限，逐项删除存储文件及其记录，失败时可用原 ID 重试。
     *
     * @param fileIds 互不重复的文件 ID，按请求顺序处理
     * @return 每项结果，遇到会话或权限失效时停止后续操作
     */
    BatchFileResultsVO batchDeleteFiles(List<Long> fileIds);

    /**
     * 检查正文和封面，本站附件须在查询范围内且实际可读。
     *
     * @param articleId 编辑的文章 ID，新建时为空
     * @param coverUrl 封面地址
     * @param markdownContent 正文原文
     */
    void checkArticleFiles(Long articleId, String coverUrl, String markdownContent);
}
