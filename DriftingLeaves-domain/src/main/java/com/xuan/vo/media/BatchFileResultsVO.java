package com.xuan.vo.media;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * 按请求中的文件 ID 顺序返回各项结果。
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
     * 返回文件 ID、状态码和处理提示。
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        /**
         * 文件 ID
         */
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
