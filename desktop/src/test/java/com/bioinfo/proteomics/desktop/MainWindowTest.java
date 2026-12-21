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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bioinfo.proteomics.client.PrideClient;
import com.bioinfo.proteomics.client.RemoteServiceException;
import com.bioinfo.proteomics.client.UniProtClient;
import com.bioinfo.proteomics.desktop.controller.MainController;
import com.bioinfo.proteomics.desktop.help.HelpWindow;
import com.bioinfo.proteomics.desktop.model.DesktopModel;
import com.bioinfo.proteomics.desktop.model.SampleFiles;
import com.bioinfo.proteomics.desktop.model.UiSettings;
import com.bioinfo.proteomics.desktop.prefs.UserPreferences;
import com.bioinfo.proteomics.parser.ParseMode;
import com.bioinfo.proteomics.service.ProteomicsService;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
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
import javafx.stage.Window;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.prefs.Preferences;

/** Drives the real FXML window on headless JavaFX, with fake UniProt and PRIDE services. */
class MainWindowTest {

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
              { "fileName": "large.mgf", "fileSizeBytes": 62914560,
                "publicFileLocations": [ { "value": "ftp://ftp.pride.ebi.ac.uk/large.mgf" } ] },
              { "fileName": "unknown.mgf",
                "publicFileLocations": [ { "value": "ftp://ftp.pride.ebi.ac.uk/unknown.mgf" } ] },
              { "fileName": "run.raw", "fileSizeBytes": 999 } ]
            """;
    private static final String MGF = "BEGIN IONS\nTITLE=m1\nPEPMASS=400\n100 1\nEND IONS\n";

    @TempDir Path downloadDir;

    private final List<String> opened = new ArrayList<>();
    private Preferences prefsNode;
    private UiSettings settings;
    private DesktopModel model;
    private Stage stage;
    private Scene scene;
    private MainController controller;

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @BeforeEach
    void openWindow() {
        prefsNode =
                Preferences.userRoot()
                        .node("com/bioinfo/proteomics/desktop/test/" + UUID.randomUUID());
        settings = new UiSettings(new UserPreferences(prefsNode));
        settings.setLocale(Locale.ENGLISH);
        ProteomicsService service =
                new ProteomicsService(
                        new UniProtClient(
                                uri -> {
                                    if (uri.getPath().endsWith("Q99999")) {
                                        throw new RemoteServiceException(uri, 404, "missing");
                                    }
                                    return "{\"primaryAccession\": \"P12345\", \"sequence\":"
                                            + " {\"value\": \"MKWVTFISLLRPKAAEK\"}}";
                                }),
                        new PrideClient(MainWindowTest::pride),
                        (uri, target, progress) -> {
                            if (uri.getPath().contains("fail")) {
                                throw new IOException("connection reset");
                            }
                            progress.accept(10);
                            progress.accept(30);
                            Files.writeString(target, MGF);
                        });
        model = new DesktopModel(service, Runnable::run, Platform::runLater, downloadDir);
        FxThread.run(
                () -> {
                    scene =
                            DesktopApp.createScene(
                                    model, settings, opened::add, 1200, 800);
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
        FxThread.run(
                () -> {
                    closeExtraWindows();
                    if (stage != null) {
                        stage.close();
                    }
                });
        try {
            prefsNode.removeNode();
        } catch (Exception ignored) {
            // Temporary node; failing to remove it must not hide a test failure.
        }
    }

    private static String pride(URI uri) throws RemoteServiceException {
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
            return "["
                    + String.join(
                            ",",
                            java.util.Collections.nCopies(
                                    DesktopModel.PRIDE_PAGE_SIZE,
                                    "{\"accession\": \"PXD000002\", \"title\": \"Found\"}"))
                    + "]";
        }
        String accession = path.substring(path.lastIndexOf('/') + 1);
        return "{\"accession\": \""
                + accession
                + "\", \"title\": \"Demo\", \"projectDescription\": \"A demo project\","
                + " \"doi\": \"10.6019/PXD000001\"}";
    }

    @Test
    void peptideTabComputesMassesDecoysAndErrors() {
        FxThread.run(
                () -> {
                    text("sequenceField", "PEPTIDE");
                    fire("calculateButton");
                    assertFalse(label("peptideSummaryLabel").isBlank());
                    assertFalse(table("chargeTable").getItems().isEmpty());
                    fire("reverseButton");
                    fire("shuffleButton");
                    check("oxidationBox", true);
                    check("aIonsBox", true);
                    text("sequenceField", "PEPXIDE");
                    fire("calculateButton");
                    assertTrue(model.statusProperty().get().error());
                    controller.calculatePeptide("SAMPLER");
                });
        assertFalse(model.peptideReportProperty().get() == null);
    }

    @Test
    void spectraTabLoadsAnnotatesComparesAndZooms() throws Exception {
        Path sample = samples().resolve("01-demo-peptides.json");
        Path issues = samples().resolve("07-parsing-errors.json");
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(1);
                    model.loadSpectra(sample, ParseMode.LENIENT);
                });
        FxThread.waitUntil(() -> !model.spectra().isEmpty());
        FxThread.run(
                () -> {
                    this.<ListView<?>>node("spectrumList").getSelectionModel().select(0);
                    fire("annotateButton");
                    fire("theoreticalButton");
                    combo("comparisonModeBox").getSelectionModel().selectNext();
                    fire("clearReferenceButton");
                    this.<ListView<?>>node("spectrumList").getSelectionModel().select(1);
                    model.useAsReference(model.spectra().get(0));
                    fire("fullViewButton");
                    text("toleranceField", "not-a-number");
                    fire("annotateButton");
                    text("toleranceField", "20,5");
                    fire("annotateButton");
                    text("usiField", "mzspec:PXD1:run:scan:1:PEPTIDE/2");
                    fire("downloadButton");
                });
        FxThread.waitUntil(() -> model.selectedSpectrumProperty().get() != null);
        FxThread.run(
                () -> {
                    fire("annotateButton");
                    clickChart();
                    dragChart();
                    scrollChart();
                    doubleClickChart();
                    controller.annotateWithPeptide("PEPTIDE");
                    model.loadSpectra(issues, ParseMode.LENIENT);
                });
        FxThread.waitUntil(() -> !model.issues().isEmpty());
        FxThread.run(
                () ->
                        assertFalse(
                                this.<ListView<?>>node("issueList").getItems().isEmpty()));
    }

    @Test
    void uniprotAndPrideTabsSearchDownloadAndConfirm() {
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(2);
                    text("accessionField", "P12345");
                    spinner("minLengthSpinner").getEditor().setText("8");
                    spinner("maxLengthSpinner").getEditor().setText("4");
                    fire("uniprotButton");
                });
        FxThread.waitUntil(() -> model.digestReportProperty().get() != null);
        FxThread.run(
                () -> {
                    assertFalse(table("digestTable").getItems().isEmpty());
                    table("digestTable").getSelectionModel().select(0);
                    settings.setLocale(Locale.FRENCH);
                    settings.setFontSize(16);
                    settings.setLocale(Locale.ENGLISH);
                });
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(3);
                    text("queryField", "");
                    fire("prideSearchButton");
                    text("queryField", "none");
                    fire("prideSearchButton");
                    text("queryField", "hemoglobin");
                    fire("prideSearchButton");
                    fire("nextPageButton");
                    fire("previousPageButton");
                    text("queryField", "PXD000001");
                    fire("prideSearchButton");
                });
        FxThread.waitUntil(() -> model.prideProjectProperty().get() != null);
        FxThread.run(
                () -> {
                    table("projectTable").getSelectionModel().select(0);
                    fireLink("doiLink");
                    fireLink("prideLink");
                    check("readableOnlyBox", false);
                    table("fileTable").getSelectionModel().select(0);
                    fire("prideDownloadButton");
                });
        FxThread.waitUntil(() -> !model.downloadingProperty().get() && !model.spectra().isEmpty());
        FxThread.run(
                () -> {
                    tabs().getSelectionModel().select(3);
                    table("fileTable").getSelectionModel().select(1);
                    confirmDialogLater(true);
                    fire("prideDownloadButton");
                });
        FxThread.waitUntil(() -> !model.downloadingProperty().get());
        FxThread.run(
                () -> {
                    table("fileTable").getSelectionModel().select(2);
                    confirmDialogLater(false);
                    fire("prideDownloadButton");
                });
    }

    @Test
    void menusHelpFooterAndShortcuts() {
        FxThread.run(
                () -> {
                    fireMenu("menu.file.openSamples");
                    fireMenu("menu.help.uniprot");
                    fireMenu("menu.help.pride");
                    fireMenu("menu.help.proforma");
                    fireRadio(settings.i18n().messages().get("menu.options.language"));
                    Menu language =
                            menuBar().getMenus().stream()
                                    .flatMap(m -> m.getItems().stream())
                                    .filter(Menu.class::isInstance)
                                    .map(Menu.class::cast)
                                    .filter(m -> "menu.options.language".equals(m.getText())
                                            || m.getItems().stream()
                                                    .anyMatch(i -> i instanceof RadioMenuItem))
                                    .findFirst()
                                    .orElse(null);
                    assertNotNull(language);
                    language.getItems().stream()
                            .filter(RadioMenuItem.class::isInstance)
                            .map(RadioMenuItem.class::cast)
                            .filter(item -> item.getUserData() instanceof Locale loc
                                    && loc.getLanguage().equals("fr"))
                            .findFirst()
                            .ifPresent(item -> item.fire());
                    fireZoom();
                    clickFooter();
                    showAndCloseDialogs();
                    controller.showHelp("spectra");
                    HelpWindow help = controller.helpWindow();
                    help.search("tolerance");
                    help.show("peptide");
                    help.stage().hide();
                    fireMenu("menu.help.guide");
                    fireHelpButtons();
                    fireKey(KeyCode.DIGIT2);
                });
        assertTrue(opened.stream().anyMatch(url -> url.contains("uniprot")));
        assertTrue(SampleFiles.directory().isPresent());
    }

    @Test
    void desktopAppStartsAndStops() {
        UserPreferences saved = UserPreferences.load();
        Locale previousLocale = saved.locale();
        int previousFont = saved.fontSize();
        try {
            FxThread.run(
                    () -> {
                        DesktopApp app = new DesktopApp();
                        Stage appStage = new Stage();
                        app.start(appStage);
                        assertEquals(DesktopApp.TITLE, appStage.getTitle());
                        app.stop();
                        appStage.close();
                    });
        } finally {
            saved.setLocale(previousLocale);
            saved.setFontSize(previousFont);
            saved.flush();
        }
    }

    private Path samples() {
        return SampleFiles.directory().orElseThrow();
    }

    private TabPane tabs() {
        return node("mainTabs");
    }

    private MenuBar menuBar() {
        return node("menuBar");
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
        this.<ButtonBase>node(id).fire();
    }

    private void fireLink(String id) {
        this.<javafx.scene.control.Hyperlink>node(id).fire();
    }

    private void check(String id, boolean selected) {
        this.<CheckBox>node(id).setSelected(selected);
    }

    private String label(String id) {
        return this.<javafx.scene.control.Label>node(id).getText();
    }

    @SuppressWarnings("unchecked")
    private <T> TableView<T> table(String id) {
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

    private void fireMenu(String key) {
        String text = settings.i18n().messages().get(key);
        for (Menu menu : menuBar().getMenus()) {
            for (MenuItem item : menu.getItems()) {
                if (text.equals(item.getText())) {
                    item.fire();
                    return;
                }
            }
        }
        throw new IllegalStateException("Menu item " + key + " not found");
    }

    private void fireRadio(String unused) {
        // Language items are built in code; switching locale is enough to retranslate the view.
        settings.setLocale(Locale.FRENCH);
        settings.setLocale(Locale.ENGLISH);
    }

    private void fireZoom() {
        for (Menu menu : menuBar().getMenus()) {
            for (MenuItem item : menu.getItems()) {
                if (item instanceof Menu sub) {
                    for (MenuItem child : sub.getItems()) {
                        if (child instanceof RadioMenuItem radio
                                && radio.getUserData() instanceof Integer size
                                && size == 16) {
                            radio.fire();
                        }
                        if (!(child instanceof RadioMenuItem)
                                && child.getOnAction() != null
                                && child.getText() != null
                                && child.getText().contains(
                                        settings.i18n().messages().get("menu.options.zoomIn"))) {
                            child.fire();
                        }
                    }
                }
            }
        }
        settings.increaseFontSize();
        settings.decreaseFontSize();
        settings.resetFontSize();
    }

    private void clickFooter() {
        scene.getRoot().lookupAll(".hyperlink").forEach(
                n -> {
                    if (n instanceof javafx.scene.control.Hyperlink link
                            && link.getOnAction() != null) {
                        link.fire();
                    }
                });
    }

    private void fireHelpButtons() {
        scene.getRoot().lookupAll(".help-button").forEach(
                n -> {
                    if (n instanceof ButtonBase button) {
                        button.fire();
                    }
                });
    }

    private void showAndCloseDialogs() {
        closeDialogsLater(null);
        fireMenu("menu.help.shortcuts");
        closeDialogsLater(null);
        fireMenu("menu.help.about");
    }

    private void confirmDialogLater(boolean accept) {
        closeDialogsLater(accept);
    }

    private void closeDialogsLater(Boolean acceptDownload) {
        Platform.runLater(
                () -> {
                    for (Window window : List.copyOf(Window.getWindows())) {
                        if (window == stage || window.getScene() == null) {
                            continue;
                        }
                        if (acceptDownload != null) {
                            window.getScene()
                                    .getRoot()
                                    .lookupAll(".button")
                                    .forEach(
                                            n -> {
                                                if (n instanceof ButtonBase button) {
                                                    String label = button.getText();
                                                    String confirm =
                                                            settings.i18n()
                                                                    .messages()
                                                                    .get("download.confirm");
                                                    boolean download =
                                                            label != null
                                                                    && label.equals(confirm);
                                                    if (download == acceptDownload) {
                                                        button.fire();
                                                    }
                                                }
                                            });
                        } else if (window instanceof Stage extra) {
                            extra.close();
                        }
                    }
                });
    }

    private void closeExtraWindows() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window != stage && window instanceof Stage extra) {
                extra.close();
            }
        }
    }

    private void clickChart() {
        chartEvent(MouseEvent.MOUSE_PRESSED, 1);
        chartEvent(MouseEvent.MOUSE_RELEASED, 1);
    }

    private void doubleClickChart() {
        chartEvent(MouseEvent.MOUSE_PRESSED, 2);
    }

    private void dragChart() {
        Node chart = node("spectrumChart");
        Bounds plot = plot(chart);
        double y = (plot.getMinY() + plot.getMaxY()) / 2;
        fireMouse(chart, MouseEvent.MOUSE_PRESSED, plot.getMinX() + 20, y, 1);
        fireMouse(chart, MouseEvent.MOUSE_DRAGGED, plot.getMinX() + 80, y, 1);
        fireMouse(chart, MouseEvent.MOUSE_RELEASED, plot.getMinX() + 80, y, 1);
    }

    private void scrollChart() {
        Node chart = node("spectrumChart");
        Bounds plot = plot(chart);
        chart.fireEvent(
                new ScrollEvent(
                        ScrollEvent.SCROLL,
                        (plot.getMinX() + plot.getMaxX()) / 2,
                        (plot.getMinY() + plot.getMaxY()) / 2,
                        (plot.getMinX() + plot.getMaxX()) / 2,
                        (plot.getMinY() + plot.getMaxY()) / 2,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0,
                        40,
                        0,
                        40,
                        ScrollEvent.HorizontalTextScrollUnits.NONE,
                        0,
                        ScrollEvent.VerticalTextScrollUnits.NONE,
                        0,
                        0,
                        null));
    }

    private void chartEvent(javafx.event.EventType<MouseEvent> type, int clicks) {
        Node chart = node("spectrumChart");
        Bounds plot = plot(chart);
        fireMouse(
                chart,
                type,
                (plot.getMinX() + plot.getMaxX()) / 2,
                (plot.getMinY() + plot.getMaxY()) / 2,
                clicks);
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
            int clicks) {
        target.fireEvent(
                new MouseEvent(
                        type,
                        x,
                        y,
                        x,
                        y,
                        MouseButton.PRIMARY,
                        clicks,
                        false,
                        false,
                        false,
                        false,
                        true,
                        false,
                        false,
                        true,
                        false,
                        false,
                        null));
    }

    private void fireKey(KeyCode code) {
        scene.getRoot()
                .fireEvent(
                        new KeyEvent(
                                KeyEvent.KEY_PRESSED,
                                "",
                                "",
                                code,
                                false,
                                true,
                                false,
                                false));
    }
}
