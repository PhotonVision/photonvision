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

package org.photonvision.vision.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.opencv.core.Point;
import org.photonvision.common.LoadJNI;
import org.photonvision.common.configuration.ConfigProvider;
import org.photonvision.common.util.TestUtils;
import org.photonvision.vision.apriltag.AprilTagFamily;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.calibration.CameraLensModel;
import org.photonvision.vision.camera.QuirkyCamera;
import org.photonvision.vision.frame.provider.FileFrameProvider;
import org.photonvision.vision.pipeline.result.CVPipelineResult;
import org.wpilib.math.geometry.Transform3d;

public class NapaAprilTagTest {
    private record Tag(int id, List<Point> corners, Transform3d pose, Transform3d altPose) {}

    private static final Supplier<CameraCalibrationCoefficients> kLifeCam =
            () -> TestUtils.get2020LifeCamCoeffs(false);
    private static final Supplier<CameraCalibrationCoefficients> kLimelight =
            () -> TestUtils.getCoeffs(TestUtils.LIMELIGHT_480P_CAL_FILE, false);

    @BeforeEach
    public void setup() throws IOException {
        LoadJNI.forceLoad(LoadJNI.JNITypes.NAPA);
        ConfigProvider.getInstance().load();
    }

    @ParameterizedTest
    @CsvSource({
        "kTag1_640_480, kTag36h11",
        "kTag1_16h5_1280, kTag16h5",
        "kTag_corner_1280, kTag16h5"
    })
    public void testMatchesUmich(TestUtils.ApriltagTestImages image, AprilTagFamily family) {
        var calibration = family == AprilTagFamily.kTag36h11 ? kLifeCam : kLimelight;
        var umich = detect(image, family, calibration, FiducialAlgorithm.Umich);
        var napa = detect(image, family, calibration, FiducialAlgorithm.Napa);

        assertFalse(umich.isEmpty());
        assertEquals(umich.size(), napa.size());
        for (int i = 0; i < umich.size(); i++) {
            var expected = umich.get(i);
            var actual = napa.get(i);
            assertEquals(expected.id(), actual.id());
            for (int k = 0; k < 4; k++) {
                var a = expected.corners().get(k);
                var b = actual.corners().get(k);
                assertEquals(a.x, b.x, 1, "corner " + k + " of tag " + expected.id());
                assertEquals(a.y, b.y, 1, "corner " + k + " of tag " + expected.id());
            }
            var translation = expected.pose().getTranslation();
            assertEquals(
                    0,
                    translation.getDistance(actual.pose().getTranslation()),
                    0.05 * translation.getNorm());
            // An ambiguous tag has two poses, and small corner differences can swap which is best
            var rotation = actual.pose().getRotation();
            assertTrue(
                    expected.pose().getRotation().relativeTo(rotation).getAngle() < 0.05
                            || expected.altPose().getRotation().relativeTo(rotation).getAngle()
                                    < 0.05,
                    "rotation of tag " + expected.id());
        }
    }

    @Test
    public void testSwitchingAlgorithmsAndFamilies() {
        var tag36h11 = TestUtils.ApriltagTestImages.kTag1_640_480;
        var tag16h5 = TestUtils.ApriltagTestImages.kTag1_16h5_1280;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().solvePNPEnabled = true;
            for (var algorithm :
                    List.of(
                            FiducialAlgorithm.Napa,
                            FiducialAlgorithm.Aruco,
                            FiducialAlgorithm.Napa,
                            FiducialAlgorithm.Umich,
                            FiducialAlgorithm.Napa)) {
                var tags = run(pipeline, tag36h11, AprilTagFamily.kTag36h11, kLifeCam, algorithm);
                assertFalse(tags.isEmpty(), algorithm.toString());
                assertEquals(detect(tag36h11, AprilTagFamily.kTag36h11, kLifeCam, algorithm), tags);
            }
            var tags =
                    run(
                            pipeline,
                            tag16h5,
                            AprilTagFamily.kTag16h5,
                            kLimelight,
                            FiducialAlgorithm.Napa);
            assertFalse(tags.isEmpty());
            assertEquals(
                    detect(tag16h5, AprilTagFamily.kTag16h5, kLimelight, FiducialAlgorithm.Napa),
                    tags);
        }
    }

    @Test
    public void testQualityFilter() {
        var image = TestUtils.ApriltagTestImages.kTag1_640_480;
        var family = AprilTagFamily.kTag36h11;
        try (var pipeline = new AprilTagPipeline()) {
            var settings = pipeline.getSettings();
            settings.decisionMargin = 0;
            assertFalse(run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa).isEmpty());

            settings.decisionMargin = Integer.MAX_VALUE;
            assertTrue(run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa).isEmpty());

            settings.decisionMargin = 0;
            settings.hammingDist = -1;
            assertTrue(run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa).isEmpty());
        }
    }

    @Test
    public void testMinTagSize() {
        var image = TestUtils.ApriltagTestImages.kTag1_640_480;
        var family = AprilTagFamily.kTag36h11;
        try (var pipeline = new AprilTagPipeline()) {
            assertFalse(run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa).isEmpty());

            pipeline.getSettings().napaMinTagPx = 400;
            assertTrue(run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa).isEmpty());
            assertFalse(run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Umich).isEmpty());
        }
    }

    @Test
    public void testCalibrationRemovedAndRestored() {
        var image = TestUtils.ApriltagTestImages.kTag1_640_480;
        var family = AprilTagFamily.kTag36h11;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().solvePNPEnabled = true;
            var calibrated = run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa);
            assertFalse(calibrated.isEmpty());

            var uncalibrated = run(pipeline, image, family, () -> null, FiducialAlgorithm.Napa);
            assertEquals(detect(image, family, () -> null, FiducialAlgorithm.Napa), uncalibrated);
            for (var tag : uncalibrated) {
                assertEquals(new Transform3d(), tag.pose());
            }

            assertEquals(
                    calibrated, run(pipeline, image, family, kLifeCam, FiducialAlgorithm.Napa));
        }
    }

    @Test
    public void testLensOnlyUsedForOpenCvCalibrations() {
        var image = TestUtils.ApriltagTestImages.kTag_corner_1280;
        var family = AprilTagFamily.kTag16h5;
        Supplier<CameraCalibrationCoefficients> stereographic =
                () -> {
                    var cal = kLimelight.get();
                    return new CameraCalibrationCoefficients(
                            cal.resolution,
                            cal.cameraIntrinsics,
                            cal.distCoeffs,
                            cal.calobjectWarp,
                            cal.observations,
                            cal.calobjectSize,
                            cal.calobjectSpacing,
                            CameraLensModel.LENSMODEL_STERIOGRAPHIC,
                            cal.optimizationInputs);
                };
        var withLens = detect(image, family, kLimelight, FiducialAlgorithm.Napa);
        var withoutLens = detect(image, family, () -> null, FiducialAlgorithm.Napa);
        var stereographicTags = detect(image, family, stereographic, FiducialAlgorithm.Napa);

        assertEquals(1, withLens.size());
        assertEquals(withoutLens.get(0).corners(), stereographicTags.get(0).corners());
        assertNotEquals(withLens.get(0).corners(), stereographicTags.get(0).corners());
    }

    private static List<Tag> detect(
            TestUtils.ApriltagTestImages image,
            AprilTagFamily family,
            Supplier<CameraCalibrationCoefficients> calibration,
            FiducialAlgorithm algorithm) {
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().solvePNPEnabled = true;
            return run(pipeline, image, family, calibration, algorithm);
        }
    }

    private static List<Tag> run(
            AprilTagPipeline pipeline,
            TestUtils.ApriltagTestImages image,
            AprilTagFamily family,
            Supplier<CameraCalibrationCoefficients> calibration,
            FiducialAlgorithm algorithm) {
        pipeline.getSettings().tagFamily = family;
        pipeline.getSettings().algorithm = algorithm;
        var tags = new ArrayList<Tag>();
        try (var frameProvider =
                new FileFrameProvider(
                        TestUtils.getApriltagImagePath(image, false),
                        TestUtils.WPI2020Image.FOV,
                        calibration.get())) {
            frameProvider.requestFrameThresholdType(pipeline.getThresholdType());
            try (CVPipelineResult result =
                    pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                for (var target : result.targets) {
                    tags.add(
                            new Tag(
                                    target.getFiducialId(),
                                    List.copyOf(target.getTargetCorners()),
                                    target.getBestCameraToTarget3d(),
                                    target.getAltCameraToTarget3d()));
                }
            }
        }
        tags.sort(Comparator.comparingInt(Tag::id));
        return tags;
    }
}
