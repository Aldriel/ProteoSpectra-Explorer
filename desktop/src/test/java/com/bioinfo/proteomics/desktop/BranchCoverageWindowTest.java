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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.client.PrideClient;
import com.bioinfo.proteomics.client.UniProtClient;
import com.bioinfo.proteomics.desktop.controller.MainController;
import com.bioinfo.proteomics.desktop.model.ComparisonMode;
import com.bioinfo.proteomics.desktop.model.DesktopModel;
import com.bioinfo.proteomics.desktop.model.SampleFiles;
import com.bioinfo.proteomics.desktop.model.UiSettings;
import com.bioinfo.proteomics.desktop.prefs.UserPreferences;
import com.bioinfo.proteomics.parser.ParseMode;
import com.bioinfo.proteomics.service.ProteomicsService;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;

/**
 * Extra window interactions that raise branch coverage. File and folder choosers stay unused:
 * Monocle throws when they open.
 */
class BranchCoverageWindowTest {

    private static final String PROXI =
            """
            [ { "usi": "mzspec:PXD1:run:scan:1:PEPTIDE/2",
                "attributes": [ { "accession": "MS:1000744", "value": "400.687" } ],
                "mzs": [148.0604, 263.0874, 227.1026], "intensities": [10, 20, 5] } ]
            """;
    private static final String FILES =
            """
            [ { "fileName": "run.mgf", "fileSizeBytes": 30,
                "publicFileLocations": [ { "value": "ftp://ftp.pride.ebi.ac.uk/run.mgf" } ] },
              { "fileName": "unknown.mgf", "fileSizeBytes": 0,
                "publicFileLocations": [ { "value": "ftp://ftp.pride.ebi.ac.uk/unknown.mgf" } ] },
              { "fileName": "run.raw", "fileSizeBytes": 999,
                "publicFileLocations": [ { "value": "ftp://ftp.pride.ebi.ac.uk/run.raw" } ] },
              { "fileName": "orphan.mgf", "fileSizeBytes": 12 } ]
            """;
    private static final String MGF = "BEGIN IONS\nTITLE=m1\nPEPMASS=400\n100 1\nEND IONS\n";

    @TempDir Path downloadDir;

    private final List<String> opened = new ArrayList<>();
    private final CountDownLatch holdDownload = new CountDownLatch(1);
    private Preferences prefsNode;
    private UiSettings settings;
    private DesktopModel model;
    private ExecutorService downloads;
    private Stage stage;
    private Scene scene;
    private MainController controller;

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
                        new UniProtClient(BranchCoverageWindowTest::uniprot),
                        new PrideClient(BranchCoverageWindowTest::pride),
                        (uri, target, progress) -> {
                            progress.accept(4);
                            if (uri.getPath().contains("unknown")) {
                                try {
                                    holdDownload.await(20, TimeUnit.SECONDS);
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                }
                            }
                            Files.writeString(target, MGF);
                        });
        downloads = Executors.newSingleThreadExecutor();
        model = new DesktopModel(service, downloads, Platform::runLater, downloadDir);
        FxThread.run(
                () -> {
                    scene = DesktopApp.createScene(model, settings, opened::add, 1200, 800);
                    controller = (MainController) scene.getUserData();
                    stage = new Stage();
                    stage.setScene(scene);
                    stage.show();
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                });
    }

    @AfterEach
    void closeWindow() throws Exception {
        holdDownload.countDown();
        if (downloads != null) {
            downloads.shutdownNow();
        }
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

    private static String uniprot(URI uri) {
        if (uri.getPath().endsWith("Q22222")) {
            return "{\"entryType\": \"UniProtKB unreviewed (TrEMBL)\","
                    + " \"primaryAccession\": \"Q22222\","
                    + " \"sequence\": {\"value\": \"MKWVTFISLLRXKAAEK\"}}";
        }
        if (uri.getPath().endsWith("Q33333")) {
            return "{\"entryType\": \"UniProtKB reviewed (Swiss-Prot)\","
                    + " \"primaryAccession\": \"Q33333\","
                    + " \"sequence\": {\"value\": \"XXXXXXXXXXXX\"}}";
        }
        return "{\"entryType\": \"UniProtKB reviewed (Swiss-Prot)\","
                + " \"primaryAccession\": \"P12345\","
                + " \"sequence\": {\"value\": \"MKWVTFISLLRPKAAEK\"}}";
    }

    private static String pride(URI uri) {
        String path = uri.getPath();
        if (path.contains("spectra")) {
            return PROXI;
        }
        if (path.endsWith("/files/all")) {
            return FILES;
        }
        if (path.endsWith("search/projects")) {
            if (uri.getQuery() != null && uri.getQuery().contains("keyword=none")) {
                return "[]";
            }
            return "[{\"accession\": \"PXD000002\", \"title\": \"Found\"},"
                    + " {\"accession\": \"PXD000099\", \"title\": \"Bare\"}]";
        }
        String accession = path.substring(path.lastIndexOf('/') + 1);
        if (accession.equals("PXD000099")) {
            return "{\"accession\": \"PXD000099\", \"title\": \"Bare\"}";
        }
        return "{\"accession\": \""
                + accession
                + "\", \"title\": \"Demo\", \"projectDescription\": \"A demo project\","
                + " \"doi\": \"10.6019/PXD000001\", \"organisms\": [\"Homo sapiens\"]}";
    }

    @Test
    void uniprotLengthRangeContextMenuAndAmbiguousResidues() {
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(2);
                    spinner("minLengthSpinner").getValueFactory().setValue(40);
                    spinner("maxLengthSpinner").getValueFactory().setValue(5);
                    spinner("minLengthSpinner").getEditor().setText("bad");
                    spinner("minLengthSpinner").getValueFactory().setValue(6);
                    spinner("maxLengthSpinner").getValueFactory().setValue(30);
                    text("accessionField", "Q22222");
                    comboMass("AVERAGE");
                    fire("uniprotButton");
                });
        FxThread.waitUntil(() -> model.digestReportProperty().get() != null);
        FxThread.run(
                () -> {
                    assertFalse(table("digestTable").getItems().isEmpty());
                    assertTrue(label("proteinSummaryLabel").contains("TrEMBL"));
                    table("digestTable").getSelectionModel().select(0);
                    fireDigestMenu();
                    doubleClickTable("digestTable");
                    table("digestTable").getSelectionModel().clearSelection();
                    showMenu(table("digestTable").getContextMenu());
                    text("accessionField", "Q33333");
                    fire("uniprotButton");
                });
        FxThread.waitUntil(
                () ->
                        model.digestReportProperty().get() != null
                                && "Q33333"
                                        .equals(
                                                model.digestReportProperty()
                                                        .get()
                                                        .protein()
                                                        .accession()));
        FxThread.run(() -> assertTrue(label("proteinSummaryLabel").length() > 10));
    }

    @Test
    void spectraMenusPeaksComparisonAndChartEdges() throws Exception {
        Path sample = SampleFiles.directory().orElseThrow().resolve("01-demo-peptides.json");
        Path unknown =
                SampleFiles.directory().orElseThrow().resolve("05-unidentified-spectra.json");
        Path bare = downloadDir.resolve("bare.json");
        Files.writeString(
                bare,
                """
                { "spectra": [ { "id": "bare", "peaks": [ [100, 0], [200, 10] ] } ] }
                """);
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(1);
                    model.loadSpectra(sample, ParseMode.LENIENT);
                });
        FxThread.waitUntil(() -> !model.spectra().isEmpty());
        FxThread.run(
                () -> {
                    list("spectrumList").getSelectionModel().select(0);
                    fire("annotateButton");
                    if (!table("annotationTable").getItems().isEmpty()) {
                        table("annotationTable").getSelectionModel().select(0);
                    }
                    clickChart(MouseButton.SECONDARY, 1);
                    clickChart(MouseButton.PRIMARY, 1, 2, 2);
                    dragWithoutPress();
                    scrollChart(0, true);
                    scrollChart(-40, true);
                    scrollChart(40, false);
                    clickPeak();
                    fireSpectrumMenu();
                    combo("comparisonModeBox").setValue(ComparisonMode.OVERLAY);
                    model.useAsReference(model.spectra().get(1));
                    this.<ComboBox<?>>node("toleranceUnitBox").setValue(null);
                    text("toleranceField", "15");
                    this.<ComboBox<Object>>node("toleranceUnitBox")
                            .getSelectionModel()
                            .select(0);
                    combo("comparisonModeBox").getSelectionModel().select(0);
                    model.loadSpectra(unknown, ParseMode.LENIENT);
                });
        FxThread.waitUntil(
                () ->
                        !model.spectra().isEmpty()
                                && model.spectra().getFirst().peptideOptional().isEmpty());
        FxThread.run(
                () -> {
                    list("spectrumList").getSelectionModel().select(0);
                    clickPeak();
                    fireSpectrumMenu();
                    model.loadSpectra(bare, ParseMode.LENIENT);
                });
        FxThread.waitUntil(
                () -> !model.spectra().isEmpty() && "bare".equals(model.spectra().getFirst().id()));
        FxThread.run(
                () -> {
                    list("spectrumList").getSelectionModel().select(0);
                    clickPeak();
                    fire("annotateButton");
                    clickPeak();
                });
    }

    @Test
    void prideKeysDoubleClickEmptyDoiCancelAndLocalCopy() throws Exception {
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(3);
                    this.<TextField>node("queryField").textProperty().set(null);
                    fire("prideSearchButton");
                    enable("previousPageButton");
                    enable("nextPageButton");
                    fire("previousPageButton");
                    fire("nextPageButton");
                    text("queryField", "hemoglobin");
                    fire("prideSearchButton");
                });
        FxThread.waitUntil(() -> !table("projectTable").getItems().isEmpty());
        FxThread.run(
                () -> {
                    enable("previousPageButton");
                    enable("nextPageButton");
                    fire("previousPageButton");
                    fire("nextPageButton");
                    table("projectTable").getSelectionModel().select(0);
                    text("queryField", "none");
                    fire("prideSearchButton");
                });
        FxThread.waitUntil(() -> table("projectTable").getItems().isEmpty());
        FxThread.run(
                () -> {
                    text("queryField", "PXD000099");
                    fire("prideSearchButton");
                });
        FxThread.waitUntil(
                () ->
                        model.prideProjectProperty().get() != null
                                && "PXD000099"
                                        .equals(model.prideProjectProperty().get().accession()));
        FxThread.run(
                () -> {
                    fireLink("doiLink");
                    fireLink("prideLink");
                    checkReadable(false);
                    table("fileTable").getSelectionModel().clearSelection();
                    enable("prideDownloadButton");
                    enable("prideSaveButton");
                    fire("prideDownloadButton");
                    fire("prideSaveButton");
                    table("fileTable").getSelectionModel().select(3);
                    enable("prideDownloadButton");
                    enable("prideSaveButton");
                    fire("prideDownloadButton");
                    fire("prideSaveButton");
                    table("fileTable").getSelectionModel().select(2);
                    enable("prideDownloadButton");
                    fire("prideDownloadButton");
                    table("fileTable").getSelectionModel().select(0);
                    fire("prideDownloadButton");
                });
        FxThread.waitUntil(() -> !model.downloadingProperty().get() && !model.spectra().isEmpty());
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(3);
                    table("fileTable").getSelectionModel().select(0);
                    fire("prideDownloadButton");
                    enterOnFiles();
                    doubleClickTable("fileTable");
                    setDownloading(true);
                    enable("prideDownloadButton");
                    enable("prideSaveButton");
                    fire("prideDownloadButton");
                    fire("prideSaveButton");
                    setDownloading(false);
                    table("fileTable").getSelectionModel().select(1);
                    fire("prideDownloadButton");
                });
        FxThread.waitUntil(this::confirmOpenDownload);
        FxThread.waitUntil(() -> model.downloadingProperty().get());
        FxThread.run(() -> fire("cancelButton"));
        holdDownload.countDown();
        FxThread.waitUntil(() -> !model.downloadingProperty().get());
        assertNotNull(controller);
    }

    private TabPane tabs() {
        return node("mainTabs");
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) {
        Node n = scene.lookup("#" + id);
        if (n == null) {
            throw new IllegalStateException("Node #" + id + " not found");
        }
        return (T) n;
    }

    private void text(String id, String value) {
        this.<TextField>node(id).setText(value);
    }

    private void fire(String id) {
        this.<javafx.scene.control.ButtonBase>node(id).fire();
    }

    private void enable(String id) {
        javafx.scene.control.ButtonBase button = node(id);
        button.disableProperty().unbind();
        button.setDisable(false);
    }

    private void fireLink(String id) {
        this.<javafx.scene.control.Hyperlink>node(id).fire();
    }

    private String label(String id) {
        return this.<javafx.scene.control.Label>node(id).getText();
    }

    @SuppressWarnings("unchecked")
    private <T> TableView<T> table(String id) {
        return node(id);
    }

    @SuppressWarnings("unchecked")
    private <T> ListView<T> list(String id) {
        return node(id);
    }

    @SuppressWarnings("unchecked")
    private <T> ComboBox<T> combo(String id) {
        return node(id);
    }

    @SuppressWarnings("unchecked")
    private Spinner<Integer> spinner(String id) {
        return node(id);
    }

    @SuppressWarnings("unchecked")
    private void comboMass(String type) {
        ComboBox<Object> box = node("digestMassTypeBox");
        box.getItems().stream()
                .filter(v -> v.toString().equals(type))
                .findFirst()
                .ifPresent(box::setValue);
    }

    private void checkReadable(boolean selected) {
        this.<javafx.scene.control.CheckBox>node("readableOnlyBox").setSelected(selected);
    }

    private void fireDigestMenu() {
        ContextMenu menu = table("digestTable").getContextMenu();
        showMenu(menu);
        for (MenuItem item : menu.getItems()) {
            if (item.getOnAction() != null) {
                item.fire();
            }
        }
        menu.hide();
    }

    private void fireSpectrumMenu() {
        ContextMenu menu = list("spectrumList").getContextMenu();
        showMenu(menu);
        for (MenuItem item : List.copyOf(menu.getItems())) {
            if (item.getOnAction() != null) {
                item.fire();
            }
        }
        menu.hide();
    }

    private void showMenu(ContextMenu menu) {
        if (menu != null) {
            menu.show(scene.getWindow(), 20, 20);
        }
    }

    private void doubleClickTable(String id) {
        TableView<?> table = table(id);
        Node row = table.lookup(".table-row-cell");
        if (row != null) {
            fireMouse(row, MouseEvent.MOUSE_CLICKED, 8, 8, MouseButton.PRIMARY, 2);
        }
    }

    private void enterOnFiles() {
        table("fileTable")
                .fireEvent(
                        new KeyEvent(
                                KeyEvent.KEY_PRESSED,
                                "",
                                "",
                                KeyCode.ENTER,
                                false,
                                false,
                                false,
                                false));
        table("fileTable")
                .fireEvent(
                        new KeyEvent(
                                KeyEvent.KEY_PRESSED,
                                "",
                                "",
                                KeyCode.A,
                                false,
                                false,
                                false,
                                false));
    }

    private void clickPeak() {
        clickChart(MouseButton.PRIMARY, 1);
    }

    private void clickChart(MouseButton button, int clicks) {
        Node chart = node("spectrumChart");
        Bounds plot = plot(chart);
        fireMouse(
                chart,
                MouseEvent.MOUSE_PRESSED,
                (plot.getMinX() + plot.getMaxX()) / 2,
                (plot.getMinY() + plot.getMaxY()) / 2,
                button,
                clicks);
        fireMouse(
                chart,
                MouseEvent.MOUSE_RELEASED,
                (plot.getMinX() + plot.getMaxX()) / 2,
                (plot.getMinY() + plot.getMaxY()) / 2,
                button,
                clicks);
    }

    private void clickChart(MouseButton button, int clicks, double x, double y) {
        Node chart = node("spectrumChart");
        fireMouse(chart, MouseEvent.MOUSE_PRESSED, x, y, button, clicks);
        fireMouse(chart, MouseEvent.MOUSE_RELEASED, x, y, button, clicks);
    }

    private void dragWithoutPress() {
        Node chart = node("spectrumChart");
        fireMouse(chart, MouseEvent.MOUSE_DRAGGED, 40, 40, MouseButton.PRIMARY, 1);
        fireMouse(chart, MouseEvent.MOUSE_RELEASED, 40, 40, MouseButton.PRIMARY, 1);
    }

    private void scrollChart(double deltaY, boolean inside) {
        Node chart = node("spectrumChart");
        Bounds plot = plot(chart);
        double x = inside ? (plot.getMinX() + plot.getMaxX()) / 2 : 2;
        double y = inside ? (plot.getMinY() + plot.getMaxY()) / 2 : 2;
        chart.fireEvent(
                new ScrollEvent(
                        ScrollEvent.SCROLL,
                        x,
                        y,
                        x,
                        y,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0,
                        deltaY,
                        0,
                        deltaY,
                        ScrollEvent.HorizontalTextScrollUnits.NONE,
                        0,
                        ScrollEvent.VerticalTextScrollUnits.NONE,
                        0,
                        0,
                        null));
    }

    private static Bounds plot(Node chart) {
        Node background = chart.lookup(".chart-plot-background");
        return background.localToScene(background.getBoundsInLocal());
    }

    private static void fireMouse(
            Node target,
            javafx.event.EventType<MouseEvent> type,
            double x,
            double y,
            MouseButton button,
            int clicks) {
        target.fireEvent(
                new MouseEvent(
                        type,
                        x,
                        y,
                        x,
                        y,
                        button,
                        clicks,
                        false,
                        false,
                        false,
                        false,
                        button == MouseButton.PRIMARY,
                        button == MouseButton.MIDDLE,
                        button == MouseButton.SECONDARY,
                        false,
                        false,
                        false,
                        null));
    }

    private boolean confirmOpenDownload() {
        FxThread.run(
                () -> {
                    for (javafx.stage.Window window :
                            List.copyOf(javafx.stage.Window.getWindows())) {
                        if (window == stage || window.getScene() == null) {
                            continue;
                        }
                        window.getScene()
                                .getRoot()
                                .lookupAll(".button")
                                .forEach(
                                        n -> {
                                            if (n instanceof javafx.scene.control.ButtonBase b
                                                    && settings.i18n()
                                                            .messages()
                                                            .get("download.confirm")
                                                            .equals(b.getText())) {
                                                b.fire();
                                            }
                                        });
                    }
                });
        return model.downloadingProperty().get();
    }

    private void setDownloading(boolean value) {
        try {
            Field field = DesktopModel.class.getDeclaredField("downloading");
            field.setAccessible(true);
            ((BooleanProperty) field.get(model)).set(value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
