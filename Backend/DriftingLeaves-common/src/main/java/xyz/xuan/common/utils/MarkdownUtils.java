package xyz.xuan.common.utils;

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
public final class MarkdownUtils {

    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder().build();
    private static final Safelist SAFELIST = new Safelist(Safelist.relaxed()) {
        /**
         * 正文图片允许使用本站的稳定对象键
         *
         * @param tag       标签名
         * @param element   当前元素
         * @param attribute 当前属性
         * @return 是否保留属性
         */
        @Override
        public boolean isSafeAttribute(String tag, Element element, Attribute attribute) {
            if ("img".equals(tag) && "src".equals(attribute.getKey())
                    && FileUtils.isValidObjectKey(attribute.getValue())) {
                return true;
            }
            return super.isSafeAttribute(tag, element, attribute);
        }
    }.addAttributes("code", "class")
            .removeProtocols("a", "href", "ftp")
            .addProtocols("a", "href", "#")
            .addEnforcedAttribute("a", "rel", "nofollow noopener noreferrer");

    private MarkdownUtils() {
    }

    /**
     * 渲染 Markdown 并过滤生成的 HTML
     *
     * @param markdown Markdown 原文
     * @return 过滤后的 HTML
     */
    public static String toHtml(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }
        return sanitize(RENDERER.render(PARSER.parse(markdown)));
    }

    /**
     * 按白名单保留正文标签和属性
     *
     * @param html HTML 片段
     * @return 过滤后的 HTML
     */
    public static String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.clean(html, "", SAFELIST, new Document.OutputSettings().prettyPrint(false));
    }
}
