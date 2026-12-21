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

package com.bioinfo.proteomics.desktop.tools;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.client.PrideClient;
import com.bioinfo.proteomics.client.UniProtClient;
import com.bioinfo.proteomics.desktop.DesktopApp;
import com.bioinfo.proteomics.desktop.FxThread;
import com.bioinfo.proteomics.desktop.model.DesktopModel;
import com.bioinfo.proteomics.desktop.model.SampleFiles;
import com.bioinfo.proteomics.desktop.model.UiSettings;
import com.bioinfo.proteomics.desktop.prefs.UserPreferences;
import com.bioinfo.proteomics.service.ProteomicsService;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.prefs.Preferences;

/**
 * Drives the screenshot helpers on a headless window. Images are written to a temporary folder,
 * never to the source tree. {@code start} and {@code main} are left uncovered because they
 * regenerate the guide screenshots and need the network.
 */
class ScreenshotGeneratorCoverageTest {

    private static final String PROXI =
            """
            [ { "usi": "mzspec:PXD1:run:scan:1:PEPTIDE/2",
                "attributes": [ { "accession": "MS:1000744", "value": "400.687" } ],
                "mzs": [148.0604, 263.0874, 227.1026], "intensities": [10, 20, 5] } ]
            """;

    @TempDir Path outputDir;

    private Preferences prefsNode;
    private DesktopModel model;
    private UiSettings settings;
    private Stage stage;
    private Scene scene;
    private ScreenshotGenerator generator;

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @BeforeEach
    void openWindow() throws Exception {
        prefsNode =
                Preferences.userRoot()
                        .node("com/bioinfo/proteomics/desktop/test/" + UUID.randomUUID());
        settings = new UiSettings(new UserPreferences(prefsNode));
        settings.setLocale(Locale.ENGLISH);
        ProteomicsService service =
                new ProteomicsService(
                        new UniProtClient(
                                uri ->
                                        "{\"primaryAccession\": \"P12345\", \"sequence\":"
                                                + " {\"value\": \"MKWVTFISLLRPKAAEK\"}}"),
                        new PrideClient(ScreenshotGeneratorCoverageTest::pride));
        model = new DesktopModel(service, Runnable::run, Platform::runLater);
        FxThread.run(
                () -> {
                    scene = DesktopApp.createScene(model, settings, url -> {}, 1200, 800);
                    stage = new Stage();
                    stage.setScene(scene);
                    stage.show();
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                });
        generator = new ScreenshotGenerator();
        set("stage", stage);
        set("scene", scene);
        set("model", model);
        set("settings", settings);
        set("samplesDir", SampleFiles.directory().orElseThrow());
        set("outputDir", outputDir);
    }

    @AfterEach
    void closeWindow() {
        FxThread.run(
                () -> {
                    if (stage != null) {
                        stage.close();
                    }
                });
        try {
            prefsNode.removeNode();
        } catch (Exception ignored) {
            // Temporary node.
        }
    }

    @Test
    void stepsAndCaptureWriteAnnotatedImages() throws Exception {
        Method steps = ScreenshotGenerator.class.getDeclaredMethod("steps", Locale.class);
        steps.setAccessible(true);
        Method capture =
                ScreenshotGenerator.class.getDeclaredMethod("capture", stepType(), Scene.class);
        capture.setAccessible(true);

        for (Locale locale : List.of(Locale.ENGLISH, Locale.FRENCH)) {
            settings.setLocale(locale);
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) steps.invoke(generator, locale);
            for (Object step : list) {
                int tab = (int) accessor(step, "tab");
                boolean help = (boolean) accessor(step, "helpWindow");
                Runnable action = (Runnable) accessor(step, "action");
                FxThread.run(
                        () -> {
                            scene.lookup("#mainTabs");
                            ((javafx.scene.control.TabPane) scene.lookup("#mainTabs"))
                                    .getSelectionModel()
                                    .select(tab);
                            try {
                                action.run();
                            } catch (RuntimeException ignored) {
                                // Network-free fakes may not fill every field of a step.
                            }
                        });
                FxThread.waitUntil(
                        () ->
                                tab != 1
                                        || !model.spectra().isEmpty()
                                        || model.statusProperty().get() != null);
                FxThread.run(
                        () -> {
                            scene.getRoot().applyCss();
                            scene.getRoot().layout();
                            Scene target = scene;
                            if (help) {
                                var helpWindow =
                                        ((com.bioinfo.proteomics.desktop.controller.MainController)
                                                        scene.getUserData())
                                                .helpWindow();
                                helpWindow.stage().show();
                                target = helpWindow.stage().getScene();
                            }
                            try {
                                capture.invoke(generator, step, target);
                            } catch (ReflectiveOperationException e) {
                                throw new IllegalStateException(e);
                            }
                        });
            }
        }
        assertTrue(Files.list(outputDir).findAny().isPresent());
    }

    @Test
    void runWaitsThenCapturesAndHelpersRejectMissingNodes() throws Exception {
        Method steps = ScreenshotGenerator.class.getDeclaredMethod("steps", Locale.class);
        steps.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) steps.invoke(generator, Locale.ENGLISH);
        Method run =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "run", List.class, int.class, Runnable.class);
        run.setAccessible(true);
        AtomicBoolean done = new AtomicBoolean();
        FxThread.run(
                () -> {
                    try {
                        run.invoke(
                                generator,
                                List.of(list.get(0)),
                                0,
                                (Runnable) () -> done.set(true));
                        // A failing step is logged and the sequence continues.
                        run.invoke(
                                generator,
                                List.of(failingStep(list.get(0))),
                                0,
                                (Runnable) () -> {});
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                });
        FxThread.waitUntil(done::get);

        Method node = ScreenshotGenerator.class.getDeclaredMethod("node", String.class);
        node.setAccessible(true);
        Method union =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "unionBounds", Scene.class, String[].class);
        union.setAccessible(true);
        Method visible =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "treeVisible", javafx.scene.Node.class);
        visible.setAccessible(true);
        FxThread.run(
                () -> {
                    try {
                        assertThrows(
                                Exception.class, () -> node.invoke(generator, "missingNode"));
                        assertTrue(union.invoke(null, scene, new String[] {"#missing"}) == null);
                        Rectangle hidden = new Rectangle(10, 10);
                        hidden.setVisible(false);
                        Rectangle flat = new Rectangle(0, 0);
                        flat.setId("flat");
                        StackPane root = new StackPane(hidden, flat);
                        Stage extra = new Stage();
                        extra.setScene(new Scene(root, 40, 40));
                        extra.show();
                        extra.getScene().getRoot().applyCss();
                        extra.getScene().getRoot().layout();
                        assertTrue(!(boolean) visible.invoke(null, hidden));
                        Rectangle orphan = new Rectangle(8, 8);
                        assertTrue(!(boolean) visible.invoke(null, orphan));
                        union.invoke(null, extra.getScene(), new String[] {"#flat"});
                        extra.close();
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                });
    }

    private Object failingStep(Object template) throws Exception {
        Class<?> type = template.getClass();
        var constructor =
                type.getDeclaredConstructor(
                        String.class, int.class, boolean.class, Runnable.class, List.class);
        constructor.setAccessible(true);
        return constructor.newInstance(
                "fail.png",
                0,
                false,
                (Runnable)
                        () -> {
                            throw new IllegalStateException("step failed");
                        },
                accessor(template, "callouts"));
    }

    private static Class<?> stepType() {
        for (Class<?> nested : ScreenshotGenerator.class.getDeclaredClasses()) {
            if (nested.getSimpleName().equals("Step")) {
                return nested;
            }
        }
        throw new IllegalStateException("Step record missing");
    }

    private static Object accessor(Object target, String name) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    private void set(String field, Object value) throws Exception {
        Field f = ScreenshotGenerator.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(generator, value);
    }

    private static String pride(URI uri) {
        if (uri.getPath().contains("spectra")) {
            return PROXI;
        }
        return "[]";
    }
}
