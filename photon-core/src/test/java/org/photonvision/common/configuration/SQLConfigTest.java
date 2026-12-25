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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.avaje.json.JsonDataException;
import io.avaje.json.JsonException;
import io.avaje.jsonb.Jsonb;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.List;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.photonvision.common.LoadJNI;
import org.photonvision.common.configuration.NeuralNetworkModelManager.Family;
import org.photonvision.common.configuration.migrations.DbMigration.Columns;
import org.photonvision.common.configuration.migrations.DbMigration.Tables;
import org.photonvision.common.hardware.Platform;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.LogLevel;
import org.photonvision.common.logging.Logger;
import org.photonvision.common.util.TestUtils;
import org.photonvision.vision.camera.PVCameraInfo;
import org.photonvision.vision.opencv.CVMat;
import org.photonvision.vision.pipeline.AdvancedPipelineSettings;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.photonvision.vision.pipeline.CVPipelineSettings;
import org.photonvision.vision.pipeline.ColoredShapePipelineSettings;
import org.photonvision.vision.pipeline.FiducialAlgorithm;
import org.photonvision.vision.pipeline.ObjectDetectionPipelineSettings;
import org.photonvision.vision.pipeline.PipelineType;
import org.photonvision.vision.pipeline.ReflectivePipelineSettings;
import org.wpilib.fields.Field;
import org.wpilib.fields.FieldTag;
import org.wpilib.fields.Fields;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.vision.camera.UsbCameraInfo;

@TestMethodOrder(OrderAnnotation.class)
public class SQLConfigTest {
    @TempDir private Path tmpDir;

    @BeforeAll
    public static void init() {
        LoadJNI.loadLibraries();
        CVMat.enablePrint(false);

        var logLevel = LogLevel.DEBUG;
        Logger.setLevel(LogGroup.Camera, logLevel);
        Logger.setLevel(LogGroup.WebServer, logLevel);
        Logger.setLevel(LogGroup.VisionModule, logLevel);
        Logger.setLevel(LogGroup.Data, logLevel);
        Logger.setLevel(LogGroup.Config, logLevel);
        Logger.setLevel(LogGroup.General, logLevel);
    }

    @AfterAll
    public static void cleanup() {
        // Reset the NNM singleton
        NeuralNetworkModelManager.getInstance(true);
    }

    @Test
    @Order(1)
    public void testNewDatabase() {
        ConfigProvider cfgLoader = new ConfigProvider(tmpDir);
        cfgLoader.load();

        assertEquals(
                cfgLoader.getExpectedVersion(),
                cfgLoader.getDbVersion(),
                "Database isn't at the correct version");
    }

    @Test
    @Order(2)
    public void testNewDatabaseFromDefault() throws IOException {
        var defaultDir = tmpDir.resolve("conf.d");
        defaultDir.toFile().mkdirs();
        FileUtils.copyFile(
                TestUtils.getConfigDirectoriesPath(false)
                        .resolve("2026.3.4-windows/photon.sqlite")
                        .toFile(),
                defaultDir.resolve("photon2026.3.4-windows.sqlite").toFile());

        var configDir = tmpDir.resolve("photonvision_config");
        configDir.toFile().mkdirs();

        ConfigProvider cfgLoader = new ConfigProvider(configDir);
        cfgLoader.load();

        assertEquals(
                cfgLoader.getExpectedVersion(),
                cfgLoader.getDbVersion(),
                "Database isn't at the correct version");
    }

    @Test
    @Order(3)
    public void testFailureRecovery() throws IOException, SQLException {
        var originalDatabase = tmpDir.resolve("photon.sqlite");
        FileUtils.copyFile(
                TestUtils.getConfigDirectoriesPath(false)
                        .resolve("2026.3.4-windows/photon.sqlite")
                        .toFile(),
                originalDatabase.toFile());
        try (Connection conn =
                DriverManager.getConnection("jdbc:sqlite:" + originalDatabase.toAbsolutePath())) {
            Statement stmt = conn.createStatement();
            stmt.execute("PRAGMA user_version = 0;"); // Force a failure by setting an unsupported
            // version
        }
        ;
        var databaseBeforeRecovery = tmpDir.resolve("photon.sqlite.before-recovery");
        Files.copy(originalDatabase, databaseBeforeRecovery);

        var cfgLoader = new ConfigProvider(tmpDir);
        cfgLoader.load();

        var backupDatabase = tmpDir.resolve("photon.sqlite.backup.1");
        assertTrue(Files.exists(backupDatabase), "Failed database backup was not created");
        assertEquals(
                -1L,
                Files.mismatch(databaseBeforeRecovery, backupDatabase),
                "Database backup does not match the database with the unsupported schema version");

        assertEquals(
                cfgLoader.getExpectedVersion(),
                cfgLoader.getDbVersion(),
                "Database isn't at the correct version");
    }

    @Test
    @Order(4)
    public void testLoad() {
        var cfgLoader = new ConfigProvider(tmpDir);

        cfgLoader.load();

        var testCamCfg =
                new CameraConfiguration(
                        PVCameraInfo.fromUsbCameraInfo(
                                new UsbCameraInfo(
                                        0, "/dev/videoN", "some_name", new String[0], -1, 01)));

        testCamCfg.pipelineSettings =
                List.of(
                        new ReflectivePipelineSettings(),
                        new AprilTagPipelineSettings(),
                        new ColoredShapePipelineSettings());

        cfgLoader.getConfig().addCameraConfig(testCamCfg);
        cfgLoader.getConfig().getNetworkConfig().ntServerAddress = "5940";
        cfgLoader.saveToDisk();

        cfgLoader.load();
        // System.out.println(cfgLoader.getConfig()); // was this left in on purpose?

        assertEquals(cfgLoader.getConfig().getNetworkConfig().ntServerAddress, "5940");
    }

    static boolean cameraConfigHasODPipeline(CameraConfiguration config) {
        return config.pipelineSettings.stream()
                .anyMatch(s -> s instanceof ObjectDetectionPipelineSettings);
    }

    void common2025p3p1Assertions(PhotonConfiguration config) {
        // Make sure we got 8 cameras
        assertEquals(8, config.getCameraConfigurations().size());

        // Make sure exactly 2 have object detection pipelines
        long count =
                config.getCameraConfigurations().values().stream()
                        .filter(SQLConfigTest::cameraConfigHasODPipeline)
                        .count();
        assertEquals(2, count);
    }

    @Test
    public void testLoadNewNNMM() throws JsonDataException, IOException {
        var folder = tmpDir.resolve("2025.3.1-old-nnmm");
        FileUtils.copyDirectory(
                TestUtils.getConfigDirectoriesPath(false).resolve("2025.3.1-old-nnmm").toFile(),
                folder.toFile());

        var cfgManager = new ConfigProvider(folder);

        // Replace global configmanager
        ConfigProvider.INSTANCE = cfgManager;

        assertDoesNotThrow(cfgManager::load);

        // System.out.println(cfgManager.getConfig());  // was this left in on purpose?
        common2025p3p1Assertions(cfgManager.getConfig());

        // And we now see two models
        NeuralNetworkModelManager.getInstance();
        // force us to allow RKNN
        NeuralNetworkModelManager.getInstance().supportedBackends.add(Family.RKNN);
        NeuralNetworkModelManager.getInstance().discoverModels();
        assertEquals(5, NeuralNetworkModelManager.getInstance().models.get(Family.RKNN).size());

        ConfigProvider.getInstance().saveToDisk();

        // Now that we have the config saved, load it again
        var reloadedProvider = new ConfigProvider(folder);
        reloadedProvider.load();
        common2025p3p1Assertions(reloadedProvider.getConfig());

        // And make sure NNPM has all 5 models
        assertEquals(
                5, reloadedProvider.getConfig().getNeuralNetworkProperties().getModels().length);

        ConfigProvider.INSTANCE = null;
    }

    @Test
    public void testMaxDetectionsMigration() throws IOException {
        var folder = tmpDir.resolve("2025.3.1-old-nnmm");
        FileUtils.copyDirectory(
                TestUtils.getConfigDirectoriesPath(false).resolve("2025.3.1-old-nnmm").toFile(),
                folder.toFile());

        var cfgManager = new ConfigProvider(folder);

        // Replace global configmanager
        ConfigProvider.INSTANCE = cfgManager;

        assertDoesNotThrow(cfgManager::load);

        Collection<CameraConfiguration> cameraConfigs =
                cfgManager.getConfig().getCameraConfigurations().values();

        for (CameraConfiguration cc : cameraConfigs) {
            for (CVPipelineSettings ps : cc.pipelineSettings) {
                if (ps instanceof AdvancedPipelineSettings adps) {
                    AdvancedPipelineSettings finalPs = adps;
                    if (finalPs.pipelineType.equals(PipelineType.AprilTag)) {
                        // Tag pipelines don't have max detections, so skip
                        continue;
                    } else if (finalPs.pipelineNickname.equals("TEST MIGRATION")) {
                        // This is our colored shape pipeline that we set to 1 before saving
                        assertEquals(1, finalPs.outputMaximumTargets);
                    } else {
                        // All others should be at default 20
                        assertEquals(20, finalPs.outputMaximumTargets);
                    }
                } else {
                    System.out.println(
                            "Skipping pipeline settings type: " + ps.getClass().getSimpleName());
                }
            }
        }

        ConfigProvider.INSTANCE = null;
    }

    private static Field testField(String name) {
        return new Field(
                name,
                "2026",
                "UnitTestGame",
                null,
                12.0,
                6.0,
                "FRC",
                List.of(new FieldTag(9, Pose3d.ZERO)));
    }

    private static void writeGlobalKey(Path dir, String key, String contents) throws SQLException {
        var url = "jdbc:sqlite:" + dir.resolve("photon.sqlite").toAbsolutePath();
        try (Connection conn = DriverManager.getConnection(url);
                PreparedStatement ps =
                        conn.prepareStatement(
                                String.format(
                                        "REPLACE INTO %s (%s, %s) VALUES (?,?)",
                                        Tables.GLOBAL,
                                        Columns.GLB_CONFIG_NAME,
                                        Columns.GLB_CONTENTS))) {
            ps.setString(1, key);
            ps.setString(2, contents);
            ps.executeUpdate();
        }
    }

    @Test
    public void testFieldLayoutNewKeyRoundTrip() {
        var folder = tmpDir.resolve("field-new-key");
        var provider = new ConfigProvider(folder);
        provider.load();

        var field = testField("NewKeyRoundTrip");
        assertTrue(
                provider.saveUploadedFieldLayout(Jsonb.instance().type(Field.class).toJson(field)));

        // TODO: Shouldn't we close the ConfigProvider before creating a new one?
        // Need to make ConfigProvider implement AutoCloseable and close the database connection in
        // close().
        var reloaded = new ConfigProvider(folder);
        reloaded.load();
        assertEquals(field, reloaded.getConfig().getFieldLayout());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"field\":{\"length\":16.541,\"width\":8.069},\"tags\":[]}",
                "{\"field-dimensions\":{\"length\":16.541,\"width\":8.069},\"tags\":[{\"ID\":9}]}",
                "{\"field-dimensions\":",
                "null",
                "{\"field-dimensions\":{\"length\":12,\"width\":6}} {}",
                "{\"field-dimensions\":{\"length\":12,\"width\":6},\"field-tags\":[{\"ID\":9}]}"
            })
    public void testInvalidFieldLayoutPreservesSavedLayout(String invalidLayout) {
        var provider = new ConfigProvider(tmpDir);
        provider.load();
        var previousField = testField("SavedLayout");
        assertTrue(
                provider.saveUploadedFieldLayout(
                        Jsonb.instance().type(Field.class).toJson(previousField)));

        assertThrows(JsonException.class, () -> provider.saveUploadedFieldLayout(invalidLayout));

        var reloaded = new ConfigProvider(tmpDir);
        reloaded.load();
        assertEquals(previousField, reloaded.getConfig().getFieldLayout());
    }

    @Test
    public void testLegacyAprilTagFieldLayout() throws IOException {
        var folder = tmpDir.resolve("2026.3.4-apriltag");
        FileUtils.copyDirectory(
                TestUtils.getConfigDirectoriesPath(false).resolve("2026.3.4-apriltag").toFile(),
                folder.toFile());
        var provider = new ConfigProvider(folder);
        provider.load();

        var updatedField = provider.getConfig().getFieldLayout();
        var field = Field.loadField(Fields.FRC_2026_REBUILT_WELDED);
        assertAll(
                "Field layout checks",
                // () -> assertEquals(field.tags, updatedField.tags),
                // ^ Works now, but will break when the tags in WPILib 2027 are updated for the new
                // coordinate system
                () -> assertEquals(field.tags.size(), updatedField.tags.size()),
                () -> assertEquals(field.length, updatedField.length),
                () -> assertEquals(field.width, updatedField.width));
    }

    @Test
    public void testFieldLayoutDefaultsWhenAbsent() throws UncheckedIOException {
        var provider = new ConfigProvider(tmpDir.resolve("field-absent"));
        provider.load();

        assertEquals(Field.loadField(Fields.DEFAULT_FIELD), provider.getConfig().getFieldLayout());
    }

    @Test
    public void testV2026p3p4WindowsPaths() throws JsonDataException, IOException {
        assumeTrue(
                Platform.isWindows(),
                "This test is only relevant on Windows, skipping on other platforms");

        var configName = "2026.3.4-windows";
        var folder = tmpDir.resolve(configName);
        FileUtils.copyDirectory(
                TestUtils.getConfigDirectoriesPath(false).resolve(configName).toFile(),
                folder.toFile());

        var cfgManager = new ConfigProvider(folder);

        cfgManager.load();

        // Make sure we have calibrated 1280x720, and the board observation paths matches
        var camCfg =
                cfgManager
                        .getConfig()
                        .getCameraConfigurations()
                        .get("1414304b-6812-487a-ab5c-89ee70704fae");
        assertEquals(1280, camCfg.calibrations.get(0).resolution.width);
        assertEquals(720, camCfg.calibrations.get(0).resolution.height);
        assertEquals(
                "C:\\Users\\matth\\Documents\\GitHub\\photonvision\\test\\photonvision_config\\calibration\\1414304b-6812-487a-ab5c-89ee70704fae\\imgs\\1280x720\\img0.png",
                camCfg.calibrations.get(0).observations.get(0).snapshotDataLocation.toString());
    }

    @Test
    public void testArucoToAprilTagPipelineMigration() throws IOException, SQLException {
        String configName = "202704-arucopipeline";
        var folder = tmpDir.resolve(configName);
        FileUtils.copyDirectory(
                TestUtils.getConfigDirectoriesPath(false).resolve(configName).toFile(),
                folder.toFile());

        var provider = new ConfigProvider(folder);
        provider.load();

        var cameras = provider.getConfig().getCameraConfigurations();
        assertEquals(1, cameras.size());
        var cc = cameras.values().iterator().next();
        boolean found = false;
        for (CVPipelineSettings ps : cc.pipelineSettings) {
            if (ps instanceof AprilTagPipelineSettings ats
                    && ats.algorithm == FiducialAlgorithm.Aruco) {
                assertEquals(PipelineType.AprilTag, ats.pipelineType);
                assertEquals(FiducialAlgorithm.Aruco, ats.algorithm);
                assertEquals(36, ats.tagFamily.name().equals("kTag36h11") ? 36 : 16);
                assertEquals(11, ats.threshWinSizes.getFirst());
                assertEquals(91, ats.threshWinSizes.getSecond());
                assertEquals(40, ats.threshStepSize);
                assertEquals(10.0, ats.threshConstant);
                assertFalse(ats.debugThreshold);
                assertTrue(ats.useCornerRefinement);
                assertFalse(ats.useAruco3);
                assertEquals(0.02, ats.aruco3MinMarkerSideRatio, 0.0);
                assertEquals(32, ats.aruco3MinCanonicalImgSide);
                assertFalse(ats.doMultiTarget);
                assertFalse(ats.doSingleTargetAlways);
                found = true;
            }
        }
        assertTrue(found, "Expected an AprilTagPipelineSettings with Aruco algorithm");

        var umich =
                (AprilTagPipelineSettings)
                        cc.pipelineSettings.stream()
                                .filter(ps -> ps.pipelineNickname.equals("UMich"))
                                .findFirst()
                                .orElseThrow();
        assertEquals(PipelineType.AprilTag, umich.pipelineType);
        assertEquals(FiducialAlgorithm.Umich, umich.algorithm);
        assertEquals(new AprilTagPipelineSettings().napaMinTagPx, umich.napaMinTagPx);
        assertFalse(umich.napaFitTagEdges);

        var url = "jdbc:sqlite:" + folder.resolve("photon.sqlite").toAbsolutePath();
        try (var conn = DriverManager.getConnection(url);
                var stmt = conn.createStatement();
                var result =
                        stmt.executeQuery(
                                """
                                SELECT pipeline.value ->> '$.algorithm'
                                FROM cameras, json_each(contents, '$.pipelineSettings') AS pipeline
                                WHERE pipeline.value ->> '$.pipelineNickname' = 'UMich'
                                """)) {
            assertTrue(result.next());
            assertEquals("Umich", result.getString(1));
        }
        ConfigProvider.INSTANCE = null;
    }
}
