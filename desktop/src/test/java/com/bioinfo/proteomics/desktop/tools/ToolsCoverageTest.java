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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.desktop.FxThread;

import javafx.geometry.BoundingBox;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Exercises the drawing helpers of the development tools without writing into the source tree
 * and without calling {@code start}, which would regenerate icons or screenshots.
 */
class ToolsCoverageTest {

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @Test
    void iconDrawingProducesPngAndIcoBytes() throws Exception {
        FxThread.run(
                () -> {
                    try {
                        Method draw = IconGenerator.class.getDeclaredMethod("draw", int.class);
                        draw.setAccessible(true);
                        WritableImage image = (WritableImage) draw.invoke(null, 16);
                        assertEquals(16, (int) image.getWidth());
                        Method png =
                                IconGenerator.class.getDeclaredMethod("png", WritableImage.class);
                        png.setAccessible(true);
                        byte[] bytes = (byte[]) png.invoke(null, image);
                        assertTrue(bytes.length > 8);
                        Method ico = IconGenerator.class.getDeclaredMethod("ico", List.class);
                        ico.setAccessible(true);
                        byte[] packed =
                                (byte[])
                                        ico.invoke(
                                                null,
                                                List.of(bytes, bytes, bytes, bytes, bytes));
                        assertTrue(packed.length > bytes.length);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                });
    }

    @Test
    void screenshotHelpersDrawCalloutsOnAScene() throws Exception {
        Method toImage =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "toBufferedImage", WritableImage.class);
        toImage.setAccessible(true);
        Method union =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "unionBounds", Scene.class, String[].class);
        union.setAccessible(true);
        Method visible =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "treeVisible", javafx.scene.Node.class);
        visible.setAccessible(true);
        Method callout =
                ScreenshotGenerator.class.getDeclaredMethod(
                        "drawCallout",
                        java.awt.Graphics2D.class,
                        int.class,
                        javafx.geometry.Bounds.class,
                        int.class,
                        int.class);
        callout.setAccessible(true);

        FxThread.call(
                () -> {
                    StackPane root = new StackPane();
                    Rectangle box = new Rectangle(40, 20);
                    box.setId("target");
                    root.getChildren().add(box);
                    Stage stage = new Stage();
                    Scene scene = new Scene(root, 200, 120);
                    stage.setScene(scene);
                    stage.show();
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    try {
                        Object bounds = union.invoke(null, scene, new String[] {"#target"});
                        assertTrue(bounds instanceof BoundingBox);
                        assertTrue((boolean) visible.invoke(null, box));
                        WritableImage image = scene.getRoot().snapshot(null, null);
                        Object buffered = toImage.invoke(null, image);
                        java.awt.image.BufferedImage bi =
                                (java.awt.image.BufferedImage) buffered;
                        callout.invoke(
                                null,
                                bi.createGraphics(),
                                1,
                                bounds,
                                bi.getWidth(),
                                bi.getHeight());
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    } finally {
                        stage.close();
                    }
                    return null;
                });
    }
}
