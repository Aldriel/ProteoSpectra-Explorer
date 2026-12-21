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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.desktop.DesktopApp;
import com.bioinfo.proteomics.desktop.FxThread;
import com.bioinfo.proteomics.desktop.model.UiSettings;
import com.bioinfo.proteomics.desktop.prefs.UserPreferences;

import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.prefs.Preferences;

/** Help window search, Escape and renderer branches that the main-window test leaves aside. */
class HelpWindowBranchTest {

    private Preferences prefsNode;
    private Stage owner;
    private HelpWindow help;

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @AfterEach
    void closeWindows() {
        FxThread.run(
                () -> {
                    if (help != null) {
                        help.stage().close();
                    }
                    if (owner != null) {
                        owner.close();
                    }
                });
        try {
            if (prefsNode != null) {
                prefsNode.removeNode();
            }
        } catch (Exception ignored) {
            // Temporary node.
        }
    }

    @Test
    void searchEscapeAndEmptyResults() {
        prefsNode =
                Preferences.userRoot()
                        .node("com/bioinfo/proteomics/desktop/test/" + UUID.randomUUID());
        UiSettings settings = new UiSettings(new UserPreferences(prefsNode));
        settings.setLocale(Locale.ENGLISH);
        List<String> opened = new ArrayList<>();
        FxThread.run(
                () -> {
                    owner = new Stage();
                    owner.setScene(new Scene(new VBox(), 400, 300));
                    owner.show();
                    help =
                            new HelpWindow(
                                    owner,
                                    settings,
                                    DesktopApp.STYLESHEET,
                                    opened::add);
                    help.show("missing-section");
                    help.search("tolerance");
                    help.stage().getScene().getAccelerators()
                            .get(new KeyCodeCombination(KeyCode.ESCAPE))
                            .run();
                    help.search("zzzz-no-hit-xyz");
                    TextField field =
                            (TextField) help.stage().getScene().lookup("#helpSearchField");
                    assertTrue(field.getText().contains("zzzz"));
                    ListView<?> list =
                            (ListView<?>) help.stage().getScene().lookup("#helpSectionList");
                    assertTrue(list.getItems().isEmpty());
                    help.stage()
                            .getScene()
                            .getAccelerators()
                            .get(new KeyCodeCombination(KeyCode.ESCAPE))
                            .run();
                    help.show("spectra");
                    help.search("spectrum");
                    Button clear =
                            help.stage().getScene().getRoot().lookupAll(".button").stream()
                                    .filter(Button.class::isInstance)
                                    .map(Button.class::cast)
                                    .filter(b -> b.getText() != null && !b.getText().isBlank())
                                    .findFirst()
                                    .orElseThrow();
                    clear.fire();
                    help.stage()
                            .getScene()
                            .getAccelerators()
                            .get(new KeyCodeCombination(KeyCode.ESCAPE))
                            .run();
                    help.show("spectra");
                    help.search("spectrum");
                    settings.setLocale(Locale.FRENCH);
                    help.show("peptide");
                    help.stage()
                            .getScene()
                            .getRoot()
                            .lookupAll(".hyperlink")
                            .forEach(
                                    n -> {
                                        if (n instanceof Hyperlink link) {
                                            link.fire();
                                        }
                                    });
                });
        FxThread.waitUntil(() -> true);
    }

    @Test
    void rendererCoversMissingImageLongColumnsAndHighlights() {
        List<String> opened = new ArrayList<>();
        FxThread.run(
                () -> {
                    HelpDocument document =
                            HelpDocument.parse(
                                    """
                                    # Rendered

                                    A **bold** word, *italic*, `code` and a [link](https://e.org).

                                    ![missing](images/no-such.png)

                                    ![present](images/en/00-overview.png)

                                    | very-long-column-header-that-exceeds-forty-characters | n |
                                    |---|---|
                                    | also a very long cell that will wrap in the table | 1 |
                                    | short |

                                    ### Deeper

                                    ```
                                    tolerance appears in the code
                                    ```
                                    """);
                    HelpRenderer renderer =
                            new HelpRenderer(
                                    List.of("tolerance", "word"),
                                    new SimpleDoubleProperty(400),
                                    opened::add);
                    VBox box = renderer.render(document.sections().getFirst());
                    assertNotNull(box.lookup(".help-table"));
                    assertNotNull(box.lookup(".help-image"));
                    TextArea code =
                            box.lookupAll(".help-code").stream()
                                    .filter(TextArea.class::isInstance)
                                    .map(TextArea.class::cast)
                                    .findFirst()
                                    .orElseThrow();
                    assertTrue(code.getStyleClass().contains(HelpRenderer.HIGHLIGHT));
                    box.lookupAll(".hyperlink")
                            .forEach(
                                    n -> {
                                        if (n instanceof Hyperlink link) {
                                            link.fire();
                                        }
                                    });
                    HelpRenderer plain =
                            new HelpRenderer(
                                    List.of(), new SimpleDoubleProperty(80), opened::add);
                    VBox again = plain.render(document.sections().getFirst());
                    Node image = again.lookup(".help-image");
                    assertNotNull(image);
                    HelpRenderer unmatched =
                            new HelpRenderer(
                                    List.of("zzzz"),
                                    new SimpleDoubleProperty(200),
                                    opened::add);
                    unmatched.render(document.sections().getFirst());
                });
        assertFalse(opened.isEmpty());
    }
}
