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

package com.bioinfo.proteomics.desktop.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bioinfo.proteomics.desktop.FxThread;
import com.bioinfo.proteomics.desktop.i18n.I18n;
import com.bioinfo.proteomics.parser.ParseMode;

import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Locale;

class ControlsBranchTest {

    @BeforeAll
    static void startToolkit() {
        FxThread.start();
    }

    @Test
    void comboNullsSpinnerTextAndEmptyDecimalCells() {
        FxThread.run(
                () -> {
                    I18n i18n = new I18n(Locale.ENGLISH);
                    ComboBox<ParseMode> box = new ComboBox<>();
                    Controls.translatedChoices(
                            box,
                            ParseMode.values(),
                            ParseMode.LENIENT,
                            mode -> "parseMode." + mode.name(),
                            i18n);
                    assertEquals("", box.getConverter().toString(null));
                    assertThrows(
                            UnsupportedOperationException.class,
                            () -> box.getConverter().fromString("x"));
                    ListCell<ParseMode> cell = box.getCellFactory().call(null);
                    cell.updateListView(null);
                    box.setValue(null);
                    i18n.setLocale(Locale.FRENCH);

                    Spinner<Integer> spinner = new Spinner<>();
                    spinner.setValueFactory(
                            new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 10, 4));
                    spinner.setEditable(true);
                    spinner.getEditor().setText("not-a-number");
                    assertEquals(4, Controls.spinnerValue(spinner));
                    spinner.getEditor().setText("7");
                    assertEquals(7, Controls.spinnerValue(spinner));

                    TableView<Double> table = new TableView<>();
                    TableColumn<Double, Double> column = new TableColumn<>("n");
                    Controls.decimalColumn(column, v -> v, 2);
                    table.getColumns().add(column);
                    table.getItems().add(1.5);
                    table.getItems().add(null);
                    TableCell<Double, Double> empty = column.getCellFactory().call(column);
                    empty.updateIndex(-1);
                    assertNull(empty.getText());
                    Controls.copyToClipboard("PEPTIDE");
                    assertEquals(
                            "PEPTIDE",
                            javafx.scene.input.Clipboard.getSystemClipboard().getString());
                });
    }
}
