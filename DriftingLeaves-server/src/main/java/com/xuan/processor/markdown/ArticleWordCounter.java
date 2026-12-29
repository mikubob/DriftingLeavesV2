package com.xuan.processor.markdown;

import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.node.Block;
import org.commonmark.node.Code;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.nibor.autolink.LinkExtractor;
import org.nibor.autolink.LinkSpan;
import org.nibor.autolink.LinkType;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从文章的语法树提取阅读文字，忽略块代码、图片替代文本、任务状态和地址。
 */
final class ArticleWordCounter {

    /** 每个汉字和每段连续的英文数字各计一字。 */
    private static final Pattern WORD = Pattern.compile("\\p{IsHan}|[a-zA-Z0-9]+");

    /** 复用 CommonMark 自动链接扩展依赖的扫描器，无需为混排 HTML 的可见文字再解析一遍 Markdown。 */
    private static final LinkExtractor LINKS = LinkExtractor.builder().build();

    /** 自动邮箱可能包含相邻汉字，只移除其中的地址部分。 */
    private static final Pattern NON_HAN = Pattern.compile("[^\\p{IsHan}]+");

    private ArticleWordCounter() {
    }

    /**
     * 纯 Markdown 只走语法树，遇到混排 HTML 时交给 jsoup 判断标签内文字是否可见。
     *
     * @param document 已解析的正文
     * @param renderer 内部分析使用的渲染器
     * @return 可见正文的字数
     */
    static long count(Node document, HtmlRenderer renderer) {
        StringBuilder text = new StringBuilder();
        CharSequence visible = appendText(document, text) ? text : htmlText(renderer.render(document));
        Matcher words = WORD.matcher(withoutAddresses(visible));
        long count = 0;
        while (words.find()) {
            count++;
        }
        return count;
    }

    /**
     * 按展示顺序拼接文字，块和单元格之间分词，行内加粗等样式不拆开连续英文。
     *
     * @param node 当前节点
     * @param text 可见文字缓冲区
     * @return 遇到原生 HTML 时返回假，改用同一棵树的渲染结果
     */
    private static boolean appendText(Node node, StringBuilder text) {
        if (node instanceof HtmlBlock || node instanceof HtmlInline) {
            return false;
        }
        if (node instanceof Text literal) {
            text.append(literal.getLiteral());
        } else if (node instanceof Code code) {
            text.append(code.getLiteral());
        } else if (node instanceof SoftLineBreak || node instanceof HardLineBreak) {
            text.append(' ');
        } else if (node instanceof Link link && link.getFirstChild() instanceof Text label
                && label == link.getLastChild() && isAddressLabel(link.getDestination(), label.getLiteral())) {
            text.append(' ');
        } else if (!(node instanceof Image)) {
            for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
                if (!appendText(child, text)) {
                    return false;
                }
            }
            if (node instanceof Block || node instanceof TableCell) {
                text.append(' ');
            }
        }
        return true;
    }

    /**
     * 排除混排 HTML 中的非正文区域，保留真实链接的文字。
     *
     * @param html 内部渲染片段
     * @return 可见文字
     */
    private static String htmlText(String html) {
        Document document = Jsoup.parseBodyFragment(html);
        document.select("pre, script, style").remove();
        for (Element link : document.select("a[href]")) {
            if (isAddressLabel(link.attr("href"), link.text())) {
                link.text(" ");
            }
        }
        return document.body().text();
    }

    /**
     * 在拼接前排除自带协议的网址和自动邮箱，避免中文路径吞掉链接外的相邻文字。
     * 相对路径即使与可见标题相同也保留标题。
     *
     * @param destination 链接目标
     * @param label 展示文字
     * @return 展示文字本身是否为地址
     */
    private static boolean isAddressLabel(String destination, String label) {
        return destination.equals("mailto:" + label)
                || destination.equals(label) && (label.contains("://") || label.startsWith("mailto:"));
    }

    /**
     * 只扫描一次可见文本中的网址和邮箱，避免把中文路径和 URL 内部的英文标点当成正文。
     *
     * @param text 语法树或 HTML 提取的可见文字
     * @return 用空格替换地址后的文字，保留邮件地址两侧的汉字
     */
    private static CharSequence withoutAddresses(CharSequence text) {
        String value = text.toString();
        if (!value.contains("://") && !value.contains("@") && !value.contains("www.")) {
            return text;
        }
        // 1. 先隔开容易被自动链接吞掉的正文，域名后有斜杠时仍识别完整路径。
        String separated = MarkdownProcessor.addressBoundaries(value).replaceAll(" $0 ");
        StringBuilder result = new StringBuilder();
        int start = 0;

        // 2. 只处理扫描器识别的区间，两个地址之间的文字保持原顺序。
        for (LinkSpan link : LINKS.extractLinks(separated)) {
            result.append(separated, start, link.getBeginIndex());
            if (link.getType() == LinkType.EMAIL) {
                String email = separated.substring(link.getBeginIndex(), link.getEndIndex());
                result.append(NON_HAN.matcher(email).replaceAll(" "));
            } else {
                result.append(' ');
            }
            start = link.getEndIndex();
        }
        return result.append(separated, start, separated.length());
    }
}
