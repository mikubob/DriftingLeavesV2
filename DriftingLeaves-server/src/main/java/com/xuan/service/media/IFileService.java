package com.xuan.service.media;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.FileQueryDTO;
import com.xuan.dto.FileUploadDTO;
import com.xuan.vo.media.BatchFileResultsVO;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 文件库管理、受控预览与公开展示图。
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
     * 技能和社交链接可使用已注册图标或公开图片。
     *
     * @param icon 图标键、图片地址或 null
     */
    void checkIcon(String icon);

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
     * 按上传者范围预览原文件。
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    void readOriginalFile(Long fileId, HttpServletRequest request, HttpServletResponse response);

    /**
     * 读取已公开的展示图，支持 HEAD 探测。
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    void readDisplayImage(Long fileId, HttpServletRequest request, HttpServletResponse response);

    /**
     * 校验文章范围、文件范围和当前引用后才处理 Range。
     *
     * @param articleId 文章 ID
     * @param fileId 文件 ID
     * @param request 原始请求
     * @param response 文件响应
     */
    void readArticleFile(Long articleId, Long fileId, HttpServletRequest request, HttpServletResponse response);
}
