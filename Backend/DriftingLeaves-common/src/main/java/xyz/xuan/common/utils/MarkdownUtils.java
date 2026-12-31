package xyz.xuan.common.utils;

import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

/**
 * 文章和经历的 Markdown 渲染与 HTML 过滤
 */
@UtilityClass
public class MarkdownUtils {

    private final Parser MARKDOWN_PARSER = Parser.builder().build();
    private final HtmlRenderer HTML_RENDERER = HtmlRenderer.builder().build();
    private final Safelist HTML_SAFELIST = new Safelist(Safelist.relaxed()) {
        /**
         * 正文图片的 src 属性允许使用本站 OSS 对象键
         *
         * @param tag       标签名
         * @param element   当前元素
         * @param attribute 当前属性
         * @return 是否保留属性
         */
        @Override
        public boolean isSafeAttribute(String tag, Element element, Attribute attribute) {
            boolean imageSource = "img".equals(tag) && "src".equals(attribute.getKey());
            if (imageSource && FileUtils.isValidObjectKey(attribute.getValue())) {
                return true;
            }
            return super.isSafeAttribute(tag, element, attribute);
        }
    }.addAttributes("code", "class")
            .removeProtocols("a", "href", "ftp")
            .addProtocols("a", "href", "#")
            .addEnforcedAttribute("a", "rel", "nofollow noopener noreferrer");

    /**
     * 渲染 Markdown 并过滤生成的 HTML
     *
     * @param markdown Markdown 原文
     * @return 过滤后的 HTML
     */
    public String toHtml(String markdown) {
        if (StrUtil.isBlank(markdown)) {
            return "";
        }
        Node document = MARKDOWN_PARSER.parse(markdown);
        String html = HTML_RENDERER.render(document);
        return sanitizeHtml(html);
    }

    /**
     * 按白名单保留正文标签和属性
     *
     * @param html HTML 片段
     * @return 过滤后的 HTML
     */
    public String sanitizeHtml(String html) {
        if (StrUtil.isBlank(html)) {
            return "";
        }
        return Jsoup.clean(html, "", HTML_SAFELIST, new Document.OutputSettings().prettyPrint(false));
    }
}
