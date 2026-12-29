package com.xuan.service.article;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.dto.article.ArticleQueryDTO;
import com.xuan.vo.article.ArticleVO;
import com.xuan.vo.article.NavigationVO;
import com.xuan.vo.article.PublicDetailVO;

/**
 * 无需登录的博客文章读取服务。
 */
public interface IArticleReadService {

    /**
     * 按多维条件的交集分页检索公开文章，不增加阅读量。
     *
     * @param articleQueryDTO 已校验的分页和筛选条件
     * @return 公开文章页，筛选隐藏分类时为空页
     */
    IPage<ArticleVO> pagePublicArticles(ArticleQueryDTO articleQueryDTO);

    /**
     * 按别名读取详情和相邻文章。
     *
     * @param slug 区分大小写的文章别名
     * @param countView 仅实际 GET 阅读时为真，HEAD 探测为假
     * @return 公开详情，不存在或不可见时抛出 404 异常
     */
    PublicDetailVO getPublicArticle(String slug, boolean countView);

    /**
     * 读取分类、标签及其公开文章数。
     *
     * @return 包含零篇展示项的导航，无数据时两个列表均为空
     */
    NavigationVO getArticleNavigation();
}
