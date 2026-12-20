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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.photonvision.common.configuration.NeuralNetworkModelManager.Family;
import org.photonvision.common.hardware.Platform;

public class NeuralNetworkModelManagerNcnnTest {
    @TempDir Path tempDir;

    @Test
    void linux64EnablesNcnnBackend() {
        Platform.overridePlatform(Platform.LINUX_64);
        var manager = NeuralNetworkModelManager.getInstance(true);
        assertTrue(manager.getSupportedBackends().contains("NCNN"));
        assertEquals(Family.NCNN.extension(), ".ncnn.param");
    }

    @Test
    void rk3588KeepsRknnWithoutNcnn() {
        Platform.overridePlatform(Platform.LINUX_RK3588_64);
        var manager = NeuralNetworkModelManager.getInstance(true);
        assertTrue(manager.getSupportedBackends().contains("RKNN"));
        assertFalse(manager.getSupportedBackends().contains("NCNN"));
    }

    @Test
    void qcs6490KeepsRubikWithoutNcnn() {
        Platform.overridePlatform(Platform.LINUX_QCS6490);
        var manager = NeuralNetworkModelManager.getInstance(true);
        assertTrue(manager.getSupportedBackends().contains("RUBIK"));
        assertFalse(manager.getSupportedBackends().contains("NCNN"));
    }

    @Test
    void extractsSupportedModelsFromExplodedResources() throws Exception {
        Path resourceDirectory = tempDir.resolve("resources/models");
        writeModelResources(resourceDirectory);
        Path outputDirectory = tempDir.resolve("extracted");
        Files.createDirectories(outputDirectory);

        try (URLClassLoader classLoader =
                new URLClassLoader(
                        new URL[] {tempDir.resolve("resources").toUri().toURL()}, null)) {
            NeuralNetworkModelManager.extractModelResources(
                    classLoader,
                    outputDirectory,
                    Set.of("yolov8-640.ncnn.param", "yolov8-640.ncnn.bin"));
        }

        assertTrue(Files.exists(outputDirectory.resolve("yolov8-640.ncnn.param")));
        assertTrue(Files.exists(outputDirectory.resolve("yolov8-640.ncnn.bin")));
        assertTrue(Files.exists(outputDirectory.resolve("AGPL-LICENSE.txt")));
    }

    @Test
    void extractsSupportedModelsFromJarResources() throws Exception {
        Path jarPath = tempDir.resolve("models.jar");
        try (JarOutputStream jarOutput = new JarOutputStream(Files.newOutputStream(jarPath))) {
            jarOutput.putNextEntry(new JarEntry("models/"));
            jarOutput.closeEntry();
            addJarResource(jarOutput, "models/yolov8-640.ncnn.param", "param");
            addJarResource(jarOutput, "models/yolov8-640.ncnn.bin", "bin");
            addJarResource(jarOutput, "models/AGPL-LICENSE.txt", "license");
        }

        Path outputDirectory = tempDir.resolve("extracted");
        Files.createDirectories(outputDirectory);
        try (URLClassLoader classLoader =
                new URLClassLoader(new URL[] {jarPath.toUri().toURL()}, null)) {
            NeuralNetworkModelManager.extractModelResources(
                    classLoader,
                    outputDirectory,
                    Set.of("yolov8-640.ncnn.param", "yolov8-640.ncnn.bin"));
        }

        assertTrue(Files.exists(outputDirectory.resolve("yolov8-640.ncnn.param")));
        assertTrue(Files.exists(outputDirectory.resolve("yolov8-640.ncnn.bin")));
        assertTrue(Files.exists(outputDirectory.resolve("AGPL-LICENSE.txt")));
    }

    private void writeModelResources(Path resourceDirectory) throws IOException {
        Files.createDirectories(resourceDirectory);
        Files.writeString(resourceDirectory.resolve("yolov8-640.ncnn.param"), "param");
        Files.writeString(resourceDirectory.resolve("yolov8-640.ncnn.bin"), "bin");
        Files.writeString(resourceDirectory.resolve("AGPL-LICENSE.txt"), "license");
    }

    private void addJarResource(JarOutputStream jarOutput, String name, String contents)
            throws IOException {
        jarOutput.putNextEntry(new JarEntry(name));
        jarOutput.write(contents.getBytes(StandardCharsets.UTF_8));
        jarOutput.closeEntry();
    }
}
