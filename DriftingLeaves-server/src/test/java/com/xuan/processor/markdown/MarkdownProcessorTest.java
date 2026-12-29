package com.xuan.processor.markdown;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** 核对 Markdown 字数边界、展示规则和并发文档隔离。 */
class MarkdownProcessorTest {

    /** 模拟四个服务共用的处理器实例。 */
    private final MarkdownProcessor processor = new MarkdownProcessor();

    /**
     * 任务标记、样式和链接地址不贡献字数，连续英文数字、行内代码或单个汉字各计一字。
     *
     * @param markdown 仅含一个可计数词的正文
     */
    @ParameterizedTest
    @ValueSource(strings = {"- [x] done", "- [ ] done", "- [X] done", "# ab**cd**123", "[猫](猫)",
            "猫 https://example.com/文章", "猫 https://example.com/a,b!go", "猫 https://example.com/a;b?x=hi",
            "猫 <author@example.com> author@example.com www.example.com", "猫https://example.com/文章",
            "https://example.com猫", "https://example.com/文章，猫。", "https://example.com/文章,猫!",
            "猫 <https://example.com/文章>", "猫 ![忽略替代文字](https://example.com/图片)", "~~~\n示例\n~~~\n\n甲",
            "    忽略代码\n\n猫", "猫 <style>body{color:red}</style><script>alert(1)</script>",
            "[**猫**](https://example.com/path \"忽略提示\")", "`inline42`"})
    void countsOneVisibleWord(String markdown) {
        assertThat(processor.countArticleWords(markdown)).isOne();
    }

    /** HTML 段落里的裸地址与普通段落使用同一规则，跳过块代码和非展示内容。 */
    @Test
    void countsMixedHtmlAndEmailBoundaries() {
        assertThat(processor.countArticleWords("前<https://example.com/文章>后")).isEqualTo(2);
        assertThat(processor.countArticleWords("前<https://example.com/文章>后 <b>文</b>")).isEqualTo(3);
        assertThat(processor.countArticleWords("<mailto:author@example.com>")).isZero();
        assertThat(processor.countArticleWords("<p>开头 https://example.com/文章</p>")).isEqualTo(2);
        assertThat(processor.countArticleWords("<p><a href='猫'>猫</a> author@example.com</p><pre>忽略</pre>")).isOne();
        assertThat(processor.countArticleWords("联系author@example.com查看，或访问https://example.com。")).isEqualTo(7);
        assertThat(processor.countArticleWords("前https://example.com/文章，后。https://example.com/另一个！")).isEqualTo(2);
    }

    /** 表头与单元格各自分词，忽略标记、链接地址和任务前缀。 */
    @Test
    void countsTableCellsAndTaskLabels() {
        assertThat(processor.countArticleWords("""
                | a | b |
                | --- | --- |
                | abc123 | [中文](https://example.com/文章) |

                - [x] done
                - [ ] todo
                """)).isEqualTo(7);
    }

    /** 紧凑和松散任务列表都把勾选状态放在首段内，控件和事件不进入展示结果。 */
    @Test
    void rendersTaskStateInsideParagraph() {
        for (String separator : List.of("\n", "\n\n")) {
            String markdown = "- [x] done" + separator + "- [ ] todo\n\n<input checked onclick='evil()'>";
            for (String html : List.of(processor.renderMessage(markdown), processor.renderExperience(markdown))) {
                assertThat(html).contains("☑ done", "☐ todo").doesNotContain("<input", "evil", "onclick");
            }
        }
    }

    /** 裸链接的中文路径和内部标点完整保留，后文不可点击，明确指定的目标不按句读拆分。 */
    @Test
    void keepsPunctuationOutsideAutomaticLinks() {
        String markdown = "https://example.com/文章，正文。 https://example.com/a,b!go [说明](https://example.com/文，章)";
        Document html = Jsoup.parseBodyFragment(processor.renderMessage(markdown));
        assertThat(html.select("a").eachAttr("href")).containsExactly(
                "https://example.com/文章", "https://example.com/a,b!go", "https://example.com/文，章");
        assertThat(html.body().text()).isEqualTo("https://example.com/文章，正文。 https://example.com/a,b!go 说明");
    }

    /** 同段中显式链接只保留指定目标，清理不合规协议后也不能重新链接标题。 */
    @Test
    void preservesExplicitLinksBesideBareUrls() {
        String markdown = """
                https://before.test/文章，正文。 <a href="https://actual.test/x">https://name.test/a</a>
                <a href="javascript:evil()"><strong>https://blocked.test/</strong></a>
                [https://label.test/](https://target.test/) https://after.test/
                """;
        for (String html : List.of(processor.renderMessage(markdown), processor.renderExperience(markdown))) {
            Document document = Jsoup.parseBodyFragment(html);
            assertThat(document.select("a")).hasSize(5);
            assertThat(document.select("a[href]").eachAttr("href")).containsExactly(
                    "https://before.test/文章", "https://actual.test/x", "https://target.test/", "https://after.test/");
            assertThat(document.select("a[href=https://actual.test/x]").text()).isEqualTo("https://name.test/a");
            assertThat(document.select("a[href=https://target.test/]").text()).isEqualTo("https://label.test/");
            assertThat(document.select("a:not([href]) strong").text()).isEqualTo("https://blocked.test/");
            assertThat(html).doesNotContain("javascript:", "evil()");
        }
    }

    /** 原生和 Markdown 代码示例保持纯文字，示例外的普通网址仍可点击。 */
    @Test
    void skipsCodeAndPreformattedTextOnly() {
        String markdown = """
                前 <code>curl https://docs.test/</code> https://outside.test/
                示例 <pre><b>https://pre.test/</b></pre> www.after.test
                `https://inline.test/`

                ~~~
                https://fenced.test/
                ~~~
                """;
        for (String html : List.of(processor.renderMessage(markdown), processor.renderExperience(markdown))) {
            Document document = Jsoup.parseBodyFragment(html);
            assertThat(document.select("a[href]").eachAttr("href")).containsExactly(
                    "https://outside.test/", "http://www.after.test");
            assertThat(document.select("code a, pre a")).isEmpty();
            assertThat(document.select("code, pre").text()).contains(
                    "curl https://docs.test/", "https://pre.test/", "https://inline.test/", "https://fenced.test/");
        }
    }

    /** 同一实例并发处理不同输入，不能串用图片白名单、引用元素、任务状态或文字。 */
    @Test
    void isolatesConcurrentDocuments() throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<?>> results = new ArrayList<>();
            for (int index = 0; index < 64; index++) {
                int number = index;
                results.add(executor.submit(() -> {
                    String url = "https://img.test/" + number;
                    String task = number % 2 == 0 ? "- [x] " : "- [ ] ";
                    String markdown = task + number + " ![图](" + url + ")";
                    String expected = (number % 2 == 0 ? "☑ " : "☐ ") + number;
                    assertThat(processor.renderMessage(markdown)).contains(expected).doesNotContain("<img", url);
                    assertThat(processor.renderExperience(markdown)).contains(expected, "src=\"" + url + "\"");
                    assertThat(processor.countArticleWords(markdown)).isOne();
                    List<Element> references = processor.articleReferences(markdown);
                    assertThat(references).singleElement().satisfies(image -> assertThat(image.attr("src")).isEqualTo(url));
                    references.getFirst().attr("src", "changed");
                    assertThat(processor.articleReferences(markdown).getFirst().attr("src")).isEqualTo(url);
                }));
            }
            for (Future<?> result : results) {
                result.get(10, TimeUnit.SECONDS);
            }
        }
    }
}
