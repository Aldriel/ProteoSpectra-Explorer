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

package com.bioinfo.proteomics.desktop.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.bioinfo.proteomics.desktop.FxThread;

import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Locale;

class ViewTranslatorTest {

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @Test
    void keysFollowTheLanguageAndUnknownTextsStay() {
        FxThread.run(
                () -> {
                    I18n i18n = new I18n(Locale.ENGLISH);
                    ViewTranslator translator = new ViewTranslator(i18n);
                    Label label = new Label("peptide.calculate");
                    Label free = new Label("m/z");
                    Label tipped = new Label("ok");
                    tipped.setTooltip(new Tooltip("tip.sequence"));
                    MenuBar bar =
                            new MenuBar(
                                    new Menu(
                                            "menu.file",
                                            null,
                                            new MenuItem("menu.file.open")));
                    VBox root = new VBox(label, free, tipped, bar);
                    translator.translate(root);
                    translator.translate(bar);
                    translator.translate((javafx.scene.Node) null);
                    String english = label.getText();
                    i18n.setLocale(Locale.FRENCH);
                    assertEquals("m/z", free.getText());
                    assertNotEquals(english, label.getText());
                });
    }
}
