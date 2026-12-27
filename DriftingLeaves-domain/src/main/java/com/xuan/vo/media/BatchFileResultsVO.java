package com.xuan.vo.media;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * <p>
 * 文件批量删除结果视图类 - 按请求中的文件 ID 顺序返回各项结果。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class BatchFileResultsVO {

    /**
     * 各文件的处理结果，含因会话或权限失效而停止的项目
     */
    private List<Item> results;

    /**
     * <p>
     * 单个文件删除结果视图类 - 返回文件 ID、状态码和处理提示。
     * </p>
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        /**
         * 文件 ID
         */
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private Long id;

        /**
         * 该项的 HTTP 状态
         */
        private int httpStatus;

        /**
         * 业务码
         */
        private String code;

        /**
         * 面向管理端的处理提示
         */
        private String msg;
    }
}
