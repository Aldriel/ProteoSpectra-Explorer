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
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bioinfo.proteomics.desktop.controller.ControllerFactory;
import com.bioinfo.proteomics.desktop.model.DesktopModel;
import com.bioinfo.proteomics.desktop.model.UiSettings;
import com.bioinfo.proteomics.desktop.prefs.UserPreferences;
import com.bioinfo.proteomics.service.ProteomicsService;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.Preferences;

class AppInfoAndFactoryTest {

    @Test
    void versionComesFromTheBuild() {
        assertEquals("ProteoSpectra-Explorer", AppInfo.NAME);
        assertFalse(AppInfo.version().isBlank());
        assertEquals("Metabolix", AppInfo.AUTHOR);
    }

    @Test
    void unknownControllerIsRejected() {
        Preferences node =
                Preferences.userRoot()
                        .node("com/bioinfo/proteomics/desktop/test/" + UUID.randomUUID());
        try {
            DesktopModel model =
                    new DesktopModel(
                            new ProteomicsService(
                                    new com.bioinfo.proteomics.client.UniProtClient(uri -> "{}"),
                                    new com.bioinfo.proteomics.client.PrideClient(uri -> "[]")),
                            Runnable::run,
                            Runnable::run);
            ControllerFactory factory =
                    new ControllerFactory(
                            model,
                            new UiSettings(new UserPreferences(node)),
                            url -> {},
                            DesktopApp.STYLESHEET);
            assertThrows(IllegalArgumentException.class, () -> factory.call(String.class));
            factory.call(com.bioinfo.proteomics.desktop.controller.MainController.class);
        } finally {
            try {
                node.removeNode();
            } catch (Exception ignored) {
                // Temporary node.
            }
        }
    }
}
