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

package com.bioinfo.proteomics.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.client.PrideClient;
import com.bioinfo.proteomics.client.UniProtClient;
import com.bioinfo.proteomics.desktop.i18n.I18n;
import com.bioinfo.proteomics.desktop.i18n.ViewTranslator;
import com.bioinfo.proteomics.desktop.model.DesktopModel;
import com.bioinfo.proteomics.model.PrideFile;
import com.bioinfo.proteomics.parser.ParseMode;
import com.bioinfo.proteomics.service.ProteomicsService;

import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Branches of the model, translator, chart helpers and application stop. */
class LeftoverBranchTest {

    @TempDir Path dir;

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @Test
    void emptySpectraUnknownSizeProgressAndStopWithoutStart() throws Exception {
        Path empty = dir.resolve("empty.json");
        Files.writeString(empty, "{\"spectra\":[]}");
        DesktopModel model =
                new DesktopModel(
                        new ProteomicsService(
                                new UniProtClient(uri -> "{}"), new PrideClient(uri -> "[]")),
                        Runnable::run,
                        Runnable::run,
                        dir);
        model.loadSpectra(empty, ParseMode.LENIENT);
        assertTrue(model.spectra().isEmpty());

        Method show =
                DesktopModel.class.getDeclaredMethod(
                        "showProgress", PrideFile.class, long.class, long.class);
        show.setAccessible(true);
        PrideFile file =
                new PrideFile("run.mgf", "PEAK", 0, URI.create("https://example.org/run.mgf"));
        show.invoke(model, file, 10L, -1L);

        FxThread.run(
                () -> {
                    new DesktopApp().stop();
                    ViewTranslator translator = new ViewTranslator(new I18n(Locale.ENGLISH));
                    Tab tab = new Tab("peptide.calculate", new VBox());
                    tab.setTooltip(new Tooltip("tip.sequence"));
                    Tab bare = new Tab("m/z");
                    translator.translate(new TabPane(tab, bare));
                    LineChart<Number, Number> chart =
                            new LineChart<>(new NumberAxis(), new NumberAxis());
                    Stage stage = new Stage();
                    stage.setScene(new javafx.scene.Scene(new StackPane(chart), 400, 300));
                    stage.show();
                    stage.close();
                });
        assertEquals(0, model.spectra().size());
    }
}
