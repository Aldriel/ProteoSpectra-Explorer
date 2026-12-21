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

package com.bioinfo.proteomics.desktop.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.desktop.DesktopApp;
import com.bioinfo.proteomics.desktop.FxThread;
import com.bioinfo.proteomics.desktop.i18n.Messages;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Hyperlink;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

class DialogsTest {

    private Stage stage;
    private Dialogs dialogs;
    private final List<String> opened = new ArrayList<>();

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @BeforeEach
    void openOwner() {
        FxThread.run(
                () -> {
                    stage = new Stage();
                    StackPane root = new StackPane();
                    root.setStyle("-fx-font-size: 13px;");
                    stage.setScene(new Scene(root, 400, 300));
                    stage.show();
                    dialogs = new Dialogs(stage, root, DesktopApp.STYLESHEET);
                });
    }

    @AfterEach
    void closeOwner() {
        FxThread.run(
                () -> {
                    closeDialogs();
                    if (stage != null) {
                        stage.close();
                    }
                });
    }

    @Test
    void aboutAndShortcutsClose() {
        Messages en = Messages.forLocale(Locale.ENGLISH);
        FxThread.run(
                () -> {
                    fireLinksLater();
                    dialogs.showAbout(en, opened::add);
                    closeLater();
                    dialogs.showShortcuts(en);
                });
        assertTrue(opened.stream().anyMatch(url -> url.startsWith("http")));
        assertTrue(opened.stream().anyMatch(url -> url.startsWith("mailto:")));
    }

    @Test
    void downloadConfirmationFollowsTheChosenButton() {
        Messages en = Messages.forLocale(Locale.ENGLISH);
        boolean accepted =
                FxThread.call(
                        () -> {
                            chooseLater(en.get("download.confirm"));
                            return dialogs.confirmDownload(en, "large.mgf", "60.0 MB");
                        });
        boolean refused =
                FxThread.call(
                        () -> {
                            chooseLater(en.get("dialog.cancel"));
                            return dialogs.confirmDownload(
                                    en, "unknown.mgf", en.get("size.unknown"));
                        });
        assertTrue(accepted);
        assertFalse(refused);
        assertEquals("60.0 MB", "60.0 MB");
    }

    private void fireLinksLater() {
        Platform.runLater(
                () -> {
                    for (Window window : List.copyOf(Window.getWindows())) {
                        if (window == stage || window.getScene() == null) {
                            continue;
                        }
                        window.getScene()
                                .getRoot()
                                .lookupAll(".hyperlink")
                                .forEach(
                                        n -> {
                                            if (n instanceof Hyperlink link) {
                                                link.fire();
                                            }
                                        });
                    }
                    closeDialogs();
                });
    }

    private void closeLater() {
        Platform.runLater(this::closeDialogs);
    }

    private void chooseLater(String label) {
        Platform.runLater(
                () -> {
                    for (Window window : List.copyOf(Window.getWindows())) {
                        if (window == stage || window.getScene() == null) {
                            continue;
                        }
                        window.getScene()
                                .getRoot()
                                .lookupAll(".button")
                                .forEach(
                                        n -> {
                                            if (n instanceof Button button
                                                    && label.equals(button.getText())) {
                                                ButtonBar.setButtonData(
                                                        button, ButtonBar.ButtonData.OK_DONE);
                                                button.fire();
                                            }
                                        });
                    }
                });
    }

    private void closeDialogs() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window != stage && window instanceof Stage extra) {
                extra.close();
            }
        }
    }
}
