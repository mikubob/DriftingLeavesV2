package xyz.xuan.server.service;

import xyz.xuan.pojo.vo.admin.PendingReviewVO;

/**
 * 后台首页待审统计服务
 */
public interface PendingReviewService {

    /**
     * 查询当前账号有权审核的各类记录数
     *
     * @return 已授权项目及其待审数
     */
    PendingReviewVO getPendingReviews();
}
