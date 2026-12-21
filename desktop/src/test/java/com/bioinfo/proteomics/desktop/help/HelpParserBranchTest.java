/*
 * Copyright 2026 Maxime Ethier - Consultant en Bioinformatique/Biocomputing Consultant
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bioinfo.proteomics.desktop.help;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** Parser branches of the Markdown subset that the bundled guides do not all use. */
class HelpParserBranchTest {

    @Test
    void paragraphsStopBeforeEveryOtherBlock() {
        HelpDocument document =
                HelpDocument.parse(
                        """
                        # Edges

                        before heading
                        ## Next

                        before table
                        | a | b
                        |---|
                        | 1 | 2 |

                        before note
                        > quoted

                        before fence
                        ```
                        code
                        ```

                        before comment
                        <!-- hidden -->

                        before image
                        ![alt](missing.png)

                        before bullet
                        - item

                        before numbered
                        1. step
                        """);
        List<Block> blocks = document.sections().getFirst().blocks();
        assertInstanceOf(Block.Paragraph.class, blocks.get(0));
        assertEquals("before heading", ((Block.Paragraph) blocks.get(0)).plainText());
        assertInstanceOf(Block.Heading.class, blocks.get(1));
        assertInstanceOf(Block.Table.class, blocks.get(3));
        assertInstanceOf(Block.Note.class, blocks.get(5));
        assertInstanceOf(Block.Code.class, blocks.get(7));
        assertInstanceOf(Block.Image.class, blocks.get(10));
        assertInstanceOf(Block.ListBlock.class, blocks.get(12));
        assertInstanceOf(Block.ListBlock.class, blocks.get(14));
    }

    @Test
    void listsNotesTablesAndUnclosedCode() {
        HelpDocument document =
                HelpDocument.parse(
                        "# Lists\r\n"
                                + "\r\n"
                                + "* star item\r\n"
                                + "  continued\r\n"
                                + "  - nested stops the continuation\r\n"
                                + "- second\r\n"
                                + "\r\n"
                                + "1. numbered\r\n"
                                + "  still numbered\r\n"
                                + "  2. next numbered stops it\r\n"
                                + "\r\n"
                                + ">\r\n"
                                + "> note after an empty quote\r\n"
                                + "\r\n"
                                + "| left | right\r\n"
                                + "| --- | ---\r\n"
                                + "| only\r\n"
                                + "\r\n"
                                + "```\r\n"
                                + "\r\n"
                                + "open fence");
        List<Block> blocks = document.sections().getFirst().blocks();
        Block.ListBlock bullets = assertInstanceOf(Block.ListBlock.class, blocks.get(0));
        assertEquals(3, bullets.items().size());
        assertTrue(bullets.plainText().contains("star item continued"));
        Block.ListBlock steps = assertInstanceOf(Block.ListBlock.class, blocks.get(1));
        assertEquals("numbered still numbered\nnext numbered stops it", steps.plainText());
        assertEquals(
                "note after an empty quote",
                assertInstanceOf(Block.Note.class, blocks.get(2)).plainText());
        Block.Table table = assertInstanceOf(Block.Table.class, blocks.get(3));
        assertEquals(2, table.header().size());
        assertEquals("only", Block.text(table.rows().getFirst().getFirst()));
        assertEquals("open fence", assertInstanceOf(Block.Code.class, blocks.get(4)).text());
    }

    @Test
    void inlineMarkupAndQueryWords() {
        List<Span> spans = HelpDocument.inline("plain **bold** `code` [l](u) *it* tail");
        assertEquals(Span.Style.BOLD, spans.get(1).style());
        assertEquals(Span.Style.CODE, spans.get(3).style());
        assertEquals(Span.Style.LINK, spans.get(5).style());
        assertEquals(Span.Style.ITALIC, spans.get(7).style());
        assertEquals(" tail", spans.getLast().text());
        assertEquals(List.of(), HelpDocument.queryWords("   "));
        assertEquals(List.of("da"), HelpDocument.queryWords("Da"));
        HelpDocument empty = HelpDocument.parse("");
        assertTrue(empty.sections().isEmpty());
        assertTrue(empty.search("x").isEmpty());
    }

    @Test
    void blocksThatEndTheDocumentAndBlankContinuations() {
        HelpDocument document =
                HelpDocument.parse(
                        "# End\n\nparagraph\ncontinues\n\n- item\n"
                                + "  \n"
                                + "  kept\n- next\n\n> first\n>\n\n"
                                + "| a | b |\n|---|---|\n| 1 | 2 |\n");
        List<Block> blocks = document.sections().getFirst().blocks();
        assertInstanceOf(Block.Paragraph.class, blocks.get(0));
        assertInstanceOf(Block.ListBlock.class, blocks.get(1));
        assertInstanceOf(Block.Note.class, blocks.get(4));
        assertInstanceOf(Block.Table.class, blocks.get(5));
        HelpDocument.parse(
                """
                # Tail

                last paragraph
                still going
                """);
        HelpDocument.parse(
                """
                # Tail

                - only
                """);
        HelpDocument.parse(
                """
                # Tail

                > only
                """);
    }
}
