/*
 * Copyright (C) Photon Vision.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.photonvision.common.configuration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class SettingsZipTest {
    @TempDir private Path tmpDir;

    private File zipWith(String entryName) throws IOException {
        var zip = tmpDir.resolve("upload.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry(entryName));
        }
        return zip.toFile();
    }

    @Test
    public void acceptsSettingsExport() throws IOException {
        assertTrue(ConfigProvider.isSettingsZip(zipWith("photon.sqlite")));
    }

    @Test
    public void rejectsObjectDetectionExport() throws IOException {
        assertFalse(
                ConfigProvider.isSettingsZip(zipWith("photonvision-object-detection-models.json")));
    }
}
