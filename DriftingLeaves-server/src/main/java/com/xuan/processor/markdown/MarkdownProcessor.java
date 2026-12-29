package com.xuan.processor.markdown;

import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.autolink.AutolinkType;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.task.list.items.TaskListItemMarker;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.CustomNode;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.SourceSpan;
import org.commonmark.node.Text;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.nibor.autolink.LinkExtractor;
import org.nibor.autolink.LinkSpan;
import org.nibor.autolink.LinkType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 复用只读的 Markdown 解析与渲染配置。语法树、HTML 文档和输出设置仅在本次调用内使用。
 */
@Component
public class MarkdownProcessor {

    /** 展示和统计都识别表格与任务，先解析任务标记再处理裸链接。 */
    private static final List<Extension> STRUCTURE = List.of(TablesExtension.create(), TaskListItemsExtension.create());

    /** 中文句读和紧邻英文域名的汉字不属于裸链接，路径中的英文标点和汉字保留。 */
    private static final Pattern ADDRESS_BOUNDARY = Pattern.compile(
            "(?i)[，。；：！？、（）【】《》“”‘’]|[,.;!:](?=\\p{IsHan})|"
                    + "(?:https?://|(?<![a-z0-9.-])www\\.)[a-z0-9.-]+(?=\\p{IsHan})");

    /** 白名单只允许网页链接，裸邮箱保留普通文字。 */
    private static final Parser DISPLAY = Parser.builder().extensions(STRUCTURE)
            .postProcessor(document -> prepareDisplay(document, true))
            .extensions(List.of(AutolinkExtension.builder().linkTypes(AutolinkType.URL, AutolinkType.WWW).build()))
            .build();

    /** 字数统计和 HTML 混排都要等到提取出可见文字后再识别裸地址。 */
    private static final Parser STRUCTURED = Parser.builder().extensions(STRUCTURE).build();

    /** 与自动链接扩展使用相同的扫描器和网页地址类型。 */
    private static final LinkExtractor WEB_LINKS = LinkExtractor.builder()
            .linkTypes(Set.of(LinkType.URL, LinkType.WWW)).build();

    /** 附件维持基础语法，保留源码位置以区分尖括号邮箱与显式协议。 */
    private static final Parser REFERENCES = Parser.builder()
            .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES).build();

    /** 对外展示先过滤地址，再按场景清理整个片段。 */
    private static final HtmlRenderer DISPLAY_RENDERER = HtmlRenderer.builder()
            .extensions(STRUCTURE).sanitizeUrls(true).build();

    /** 内部分析保留原地址供校验，输出禁止直接用作响应。 */
    private static final HtmlRenderer ANALYSIS_RENDERER = HtmlRenderer.builder().extensions(STRUCTURE).build();

    /** 留言不允许图片。 */
    private static final Safelist MESSAGE = allowedHtml(Safelist.basic());

    /** 简历正文额外允许基本图片属性和 HTTP(S) 图片。 */
    private static final Safelist EXPERIENCE = allowedHtml(Safelist.basicWithImages());

    /**
     * 统计可见正文，普通文章直接读取语法树，混排 HTML 时才解析渲染结果。
     *
     * @param markdown 文章原文
     * @return 汉字和连续英文数字词总数，空正文为零
     */
    public long countArticleWords(String markdown) {
        return ArticleWordCounter.count(STRUCTURED.parse(markdown), ANALYSIS_RENDERER);
    }

    /**
     * 提取正文中真正渲染出的图片及链接，保留原始协议供媒体服务校验。
     *
     * @param markdown 文章原文
     * @return 当前文档中的图片和链接元素，代码示例不参与授权
     */
    public List<Element> articleReferences(String markdown) {
        // 1. 仅剔除解析器为尖括号邮箱生成的协议，显式链接和原生 HTML 仍须校验。
        Node document = REFERENCES.parse(markdown);
        document.accept(new AbstractVisitor() {
            /**
             * 结合原文位置识别尖括号邮箱，避免误放行同名的显式链接。
             *
             * @param link 当前链接节点
             */
            @Override
            public void visit(Link link) {
                List<SourceSpan> spans = link.getSourceSpans();
                if (spans.size() == 1 && link.getFirstChild() instanceof Text text
                        && link.getDestination().equals("mailto:" + text.getLiteral())
                        && markdown.startsWith("<" + text.getLiteral() + ">", spans.getFirst().getInputIndex())) {
                    link.unlink();
                }
            }
        });

        // 2. 保留 CommonMark 对原生 HTML、转义及引用式链接的处理，不发起网络请求。
        Document html = Jsoup.parseBodyFragment(ANALYSIS_RENDERER.render(document));
        html.select("pre, code").remove();
        return html.select("img[src], a[href]");
    }

    /**
     * 渲染 Markdown 留言，纯文本由调用方单独转义。
     *
     * @param markdown 留言原文
     * @return 不含图片和交互控件的安全 HTML
     */
    public String renderMessage(String markdown) {
        return render(markdown, MESSAGE);
    }

    /**
     * 渲染公开简历经历。
     *
     * @param markdown 经历原文
     * @return 允许安全图片的 HTML
     */
    public String renderExperience(String markdown) {
        return render(markdown, EXPERIENCE);
    }

    /**
     * 在各自的基础白名单上增加标题和表格，只保留 HTTP(S) 超链接。
     *
     * @param base 按场景创建的独立白名单
     * @return 后续只读的展示规则
     */
    private static Safelist allowedHtml(Safelist base) {
        return base.addTags("h1", "h2", "h3", "h4", "h5", "h6", "hr", "del",
                        "table", "thead", "tbody", "tr", "th", "td")
                .removeProtocols("a", "href", "ftp", "mailto");
    }

    /**
     * 为展示和统计提供相同的裸链接分隔规则，匹配器只属于本次扫描。
     *
     * @param text 待扫描的可见文字
     * @return 句读或紧邻汉字的域名匹配器
     */
    static Matcher addressBoundaries(String text) {
        return ADDRESS_BOUNDARY.matcher(text);
    }

    /**
     * 将任务状态放入列表首段，按句读拆分文本节点，避免自动链接吞掉后文。
     *
     * @param document 当前请求的语法树
     * @param splitUrls 纯 Markdown 在自动链接扩展运行前分隔句读，混排内容留给 HTML 文本节点处理
     * @return 已替换任务节点的同一棵树
     */
    private static Node prepareDisplay(Node document, boolean splitUrls) {
        document.accept(new AbstractVisitor() {
            /**
             * 扩展把标记插在段落前，移入段内才能同时兼容松散列表和紧凑列表。
             *
             * @param node 任务标记或表格等扩展节点
             */
            @Override
            public void visit(CustomNode node) {
                if (node instanceof TaskListItemMarker marker) {
                    marker.getNext().prependChild(new Text(marker.isChecked() ? "☑ " : "☐ "));
                    node.unlink();
                } else {
                    visitChildren(node);
                }
            }

            /**
             * 只拆分可能含裸网址的文字，保留所有原始字符及显式链接的目标。
             *
             * @param text 普通文字节点
             */
            @Override
            public void visit(Text text) {
                String value = text.getLiteral();
                if (!splitUrls || !mayContainUrl(value)) {
                    return;
                }
                String[] parts = ADDRESS_BOUNDARY.splitWithDelimiters(value, -1);
                if (parts.length > 1) {
                    for (String part : parts) {
                        if (!part.isEmpty()) {
                            text.insertBefore(new Text(part));
                        }
                    }
                    text.unlink();
                }
            }
        });
        return document;
    }

    /**
     * 先渲染再清理，避免直接输出用户混排的 HTML。
     *
     * @param markdown 待展示原文
     * @param allowed 当前场景的白名单
     * @return 已清理且保留换行的 HTML
     */
    private String render(String markdown, Safelist allowed) {
        // 1. 行内 HTML 的起止标签是独立节点，自动链接扩展无法判断其间的文字是否已经在链接内。
        // 出现小于号就按可能混排处理，具体标签和作用范围交给 jsoup 判断。
        boolean mixed = markdown.indexOf('<') >= 0;
        Node document = mixed ? prepareDisplay(STRUCTURED.parse(markdown), false) : DISPLAY.parse(markdown);
        Document html = Jsoup.parseBodyFragment(DISPLAY_RENDERER.render(document));

        // 2. 让 jsoup 确定实际嵌套关系。先收集再替换，避免重复扫描刚生成的链接。
        if (mixed) {
            List<TextNode> candidates = html.body().nodeStream(TextNode.class)
                    .filter(text -> mayContainUrl(text.getWholeText()))
                    .filter(text -> text.parentElement().closest("a, code, pre, textarea, title") == null)
                    .toList();
            candidates.forEach(MarkdownProcessor::linkifyText);
        }

        // 3. 用户输入和新生成的链接统一经过场景白名单，不重新解析 HTML。
        Document clean = new Cleaner(allowed).clean(html);
        clean.outputSettings().prettyPrint(false);
        return clean.body().html();
    }

    /**
     * 跳过没有网址前缀的普通文字，减少不必要的句读拆分。
     *
     * @param text 当前文字
     * @return 是否可能包含裸网址
     */
    private static boolean mayContainUrl(String text) {
        return text.contains("://") || text.contains("www.");
    }

    /**
     * 在混排 HTML 的普通文字中用扫描器定位网址，按原顺序插入节点，文字不作为 HTML 解释。
     *
     * @param text 现有链接和代码示例之外的文字节点
     */
    private static void linkifyText(TextNode text) {
        String value = text.getWholeText();
        int offset = 0;
        int start = 0;
        for (String part : ADDRESS_BOUNDARY.splitWithDelimiters(value, -1)) {
            for (LinkSpan link : WEB_LINKS.extractLinks(part)) {
                String label = part.substring(link.getBeginIndex(), link.getEndIndex());
                String url = link.getType() == LinkType.WWW ? "http://" + label : label;
                int begin = offset + link.getBeginIndex();
                if (start < begin) {
                    text.before(new TextNode(value.substring(start, begin)));
                }
                text.before(new Element("a").attr("href", url).text(label));
                start = offset + link.getEndIndex();
            }
            offset += part.length();
        }
        text.text(value.substring(start));
    }
}
