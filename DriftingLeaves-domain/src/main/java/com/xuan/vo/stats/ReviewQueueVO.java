package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 待审队列，单独标明当前账号是否可以审核。
 */
@Data
@AllArgsConstructor
public class ReviewQueueVO {

    /**
     * 查询和审核的有效范围
     */
    private String scope;

    /**
     * 能否审核当前队列
     */
    private boolean canReview;

    /**
     * 待审预览分页
     */
    private Items items;

    /**
     * 队列使用统一的分页字段。
     */
    @Data
    @AllArgsConstructor
    public static class Items {

        /**
         * 当前页码
         */
        private long page;

        /**
         * 每页条数
         */
        private long pageSize;

        /**
         * 待审条数
         */
        private long total;

        /**
         * 待审总页数
         */
        private long totalPages;

        /**
         * 当前页预览
         */
        private List<PreviewVO> records;
    }
}
