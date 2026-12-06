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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Point;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.objdetect.Objdetect;
import org.photonvision.common.LoadJNI;
import org.photonvision.common.configuration.ConfigProvider;
import org.photonvision.common.util.TestUtils;
import org.photonvision.vision.apriltag.AprilTagFamily;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.calibration.CameraLensModel;
import org.photonvision.vision.calibration.JsonMatOfDouble;
import org.photonvision.vision.camera.QuirkyCamera;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.frame.FrameStaticProperties;
import org.photonvision.vision.frame.FrameThresholdType;
import org.photonvision.vision.frame.provider.FileFrameProvider;
import org.photonvision.vision.opencv.CVMat;
import org.photonvision.vision.pipeline.result.CVPipelineResult;
import org.photonvision.vision.target.TargetModel;
import org.wpilib.fields.Field;
import org.wpilib.fields.FieldTag;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.geometry.Translation3d;
import org.wpilib.math.util.Units;

public class AprilTagTest {
    private record Tag(int id, List<Point> corners, Transform3d bestPose, Transform3d altPose) {}

    @BeforeEach
    public void setup() throws IOException {
        LoadJNI.forceLoad(LoadJNI.JNITypes.NAPA);
        ConfigProvider.getInstance().load();
    }

    @Test
    public void testApriltagFacingCamera() {
        Transform3d pose;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().inputShouldShow = true;
            pipeline.getSettings().outputShouldDraw = true;
            pipeline.getSettings().solvePNPEnabled = true;
            pipeline.getSettings().cornerDetectionAccuracyPercentage = 4;
            pipeline.getSettings().cornerDetectionUseConvexHulls = true;
            pipeline.getSettings().targetModel = TargetModel.kAprilTag6p5in_36h11;
            pipeline.getSettings().tagFamily = AprilTagFamily.kTag36h11;

            try (var frameProvider =
                    new FileFrameProvider(
                            TestUtils.getApriltagImagePath(
                                    TestUtils.ApriltagTestImages.kTag1_640_480, false),
                            TestUtils.WPI2020Image.FOV,
                            TestUtils.get2020LifeCamCoeffs(false))) {
                frameProvider.requestFrameThresholdType(pipeline.getThresholdType());

                try (CVPipelineResult pipelineResult =
                        pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                    TestUtils.printTestResultsWithLocation(pipelineResult);

                    // Draw on input
                    var outputPipe = new OutputStreamPipeline();
                    var ret =
                            outputPipe.process(
                                    pipelineResult.inputAndOutputFrame,
                                    pipeline.getSettings(),
                                    pipelineResult.targets);

                    TestUtils.showImage(
                            ret.inputAndOutputFrame.processedImage.getMat(),
                            "Pipeline output",
                            999999);

                    // these numbers are not *accurate*, but they are known and expected
                    var target = pipelineResult.targets.get(0);

                    // Test corner order
                    var corners = target.getTargetCorners();
                    assertEquals(260, corners.get(0).x, 10);
                    assertEquals(245, corners.get(0).y, 10);
                    assertEquals(315, corners.get(1).x, 10);
                    assertEquals(245, corners.get(1).y, 10);
                    assertEquals(315, corners.get(2).x, 10);
                    assertEquals(190, corners.get(2).y, 10);
                    assertEquals(260, corners.get(3).x, 10);
                    assertEquals(190, corners.get(3).y, 10);

                    pose = target.getBestCameraToTarget3d();
                }
            }
        }
        // Test pose estimate translation
        assertEquals(2, pose.getTranslation().getX(), 0.2);
        assertEquals(0.1, pose.getTranslation().getY(), 0.2);
        assertEquals(0.0, pose.getTranslation().getZ(), 0.2);

        // Test pose estimate rotation
        // We expect the object axes to be in NWU, with the x-axis coming out of the tag
        // This visible tag is facing the camera almost parallel, so in world space:

        // The object's X axis should be (-1, 0, 0)
        assertEquals(-1, new Translation3d(1, 0, 0).rotateBy(pose.getRotation()).getX(), 0.1);
        // The object's Y axis should be (0, -1, 0)
        assertEquals(-1, new Translation3d(0, 1, 0).rotateBy(pose.getRotation()).getY(), 0.1);
        // The object's Z axis should be (0, 0, 1)
        assertEquals(1, new Translation3d(0, 0, 1).rotateBy(pose.getRotation()).getZ(), 0.1);
    }

    @Test
    public void testApriltagDistorted() {
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().inputShouldShow = true;
            pipeline.getSettings().outputShouldDraw = true;
            pipeline.getSettings().solvePNPEnabled = true;
            pipeline.getSettings().cornerDetectionAccuracyPercentage = 4;
            pipeline.getSettings().cornerDetectionUseConvexHulls = true;
            pipeline.getSettings().tagFamily = AprilTagFamily.kTag16h5;

            try (var frameProvider =
                    new FileFrameProvider(
                            TestUtils.getApriltagImagePath(
                                    TestUtils.ApriltagTestImages.kTag_corner_1280, false),
                            TestUtils.WPI2020Image.FOV,
                            TestUtils.getCoeffs(TestUtils.LIMELIGHT_480P_CAL_FILE, false))) {
                frameProvider.requestFrameThresholdType(pipeline.getThresholdType());

                try (CVPipelineResult pipelineResult =
                        pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                    TestUtils.printTestResultsWithLocation(pipelineResult);

                    // Draw on input
                    var outputPipe = new OutputStreamPipeline();
                    var ret =
                            outputPipe.process(
                                    pipelineResult.inputAndOutputFrame,
                                    pipeline.getSettings(),
                                    pipelineResult.targets);

                    TestUtils.showImage(
                            ret.inputAndOutputFrame.processedImage.getMat(),
                            "Pipeline output",
                            999999);

                    // these numbers are not *accurate*, but they are known and expected
                    var pose = pipelineResult.targets.get(0).getBestCameraToTarget3d();
                    assertEquals(4.14, pose.getTranslation().getX(), 0.2);
                    assertEquals(2, pose.getTranslation().getY(), 0.2);
                    assertEquals(0.0, pose.getTranslation().getZ(), 0.2);
                }
            }
        }
    }

    @Test
    public void testManyDetections() {
        // Given a 36h11 pipeline
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().inputShouldShow = true;
            pipeline.getSettings().outputShouldDraw = true;
            pipeline.getSettings().solvePNPEnabled = true;
            pipeline.getSettings().cornerDetectionAccuracyPercentage = 4;
            pipeline.getSettings().cornerDetectionUseConvexHulls = true;
            pipeline.getSettings().tagFamily = AprilTagFamily.kTag36h11;
            pipeline.getSettings().outputMaximumTargets = 3; // bogus

            // when we have a picture with 280 targets
            try (var frameProvider =
                    new FileFrameProvider(
                            TestUtils.getApriltagImagePath(
                                    TestUtils.ApriltagTestImages.k36h11_stress_test, false),
                            TestUtils.WPI2020Image.FOV,
                            TestUtils.getCoeffs(TestUtils.LIMELIGHT_480P_CAL_FILE, false))) {
                frameProvider.requestFrameThresholdType(pipeline.getThresholdType());

                try (CVPipelineResult pipelineResult =
                        pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                    // the pipeline will only give us Byte.MAX_VALUE many
                    assertEquals(Byte.MAX_VALUE, pipelineResult.targets.size());
                }
            }
        }
    }

    @Test
    public void testSwitchDetectorWithoutCalibration() {
        try (var pipeline = new AprilTagPipeline();
                var frameProvider =
                        new FileFrameProvider(
                                TestUtils.getApriltagImagePath(
                                        TestUtils.ApriltagTestImages.kTag1_640_480, false),
                                TestUtils.WPI2020Image.FOV)) {
            frameProvider.requestFrameThresholdType(pipeline.getThresholdType());
            var settings = pipeline.getSettings();
            settings.decisionMargin = Integer.MAX_VALUE; // ArUco ignores this limit.
            settings.solvePNPEnabled = true;

            try (var result = pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                assertEquals(0, result.targets.size());
            }
            settings.algorithm = FiducialAlgorithm.Aruco;
            try (var result = pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                assertEquals(1, result.targets.size());
                assertEquals(1, result.targets.getFirst().getFiducialId());
            }
            settings.algorithm = FiducialAlgorithm.Umich;
            try (var result = pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                assertEquals(0, result.targets.size());
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"Umich, false", "Aruco, false", "Aruco, true", "Napa, false"})
    public void testMultiTagPreservesTagOrientation(
            FiducialAlgorithm algorithm, boolean doSingleTargetAlways) {
        int width = 640;
        int height = 480;
        int focalLength = 800;
        int markerSize = 81; // The first and last pixels span 80 px.
        double tagDistance = Units.inchesToMeters(6.5) * focalLength / (markerSize - 1);
        double metersPerPixel = tagDistance / focalLength;
        int[] centerXs = {200, 440};
        int[] centerYs = {200, 280};
        var facingCamera = new Rotation3d(0, 0, Math.PI);
        var tags =
                List.of(
                        new FieldTag(
                                0,
                                new Pose3d(
                                        tagDistance,
                                        (width / 2 - centerXs[0]) * metersPerPixel,
                                        (height / 2 - centerYs[0]) * metersPerPixel,
                                        facingCamera)),
                        new FieldTag(
                                1,
                                new Pose3d(
                                        tagDistance,
                                        (width / 2 - centerXs[1]) * metersPerPixel,
                                        (height / 2 - centerYs[1]) * metersPerPixel,
                                        facingCamera)));
        var field = new Field("test", "", "", null, 10, 10, "FRC", tags);
        var config = ConfigProvider.getInstance().getConfig();
        var previousField = config.getFieldLayout();
        config.setFieldLayout(field);

        try (var calibration =
                        new CameraCalibrationCoefficients(
                                new Size(width, height),
                                new JsonMatOfDouble(
                                        3,
                                        3,
                                        new double[] {
                                            focalLength,
                                            0,
                                            width / 2.0,
                                            0,
                                            focalLength,
                                            height / 2.0,
                                            0,
                                            0,
                                            1
                                        }),
                                new JsonMatOfDouble(1, 8, new double[8]),
                                new double[0],
                                List.of(),
                                new Size(),
                                1,
                                CameraLensModel.LENSMODEL_OPENCV,
                                null);
                var pipeline = new AprilTagPipeline()) {
            var settings = pipeline.getSettings();
            settings.algorithm = algorithm;
            if (algorithm == FiducialAlgorithm.Aruco) {
                settings.decisionMargin = Integer.MAX_VALUE;
            }
            settings.tagFamily = AprilTagFamily.kTag36h11;
            settings.solvePNPEnabled = true;
            settings.doMultiTarget = true;
            settings.doSingleTargetAlways = doSingleTargetAlways;

            var image = new Mat(height, width, CvType.CV_8UC1, new Scalar(255));
            var marker = new Mat();
            var dictionary = Objdetect.getPredefinedDictionary(Objdetect.DICT_APRILTAG_36h11);
            for (int id = 0; id < tags.size(); id++) {
                Objdetect.generateImageMarker(dictionary, id, markerSize, marker, 1);
                // OpenCV generates these codes upside down relative to printed AprilTags.
                Core.flip(marker, marker, -1);
                int left = centerXs[id] - markerSize / 2;
                int top = centerYs[id] - markerSize / 2;
                var region = image.submat(top, top + markerSize, left, left + markerSize);
                marker.copyTo(region);
                region.release();
            }
            marker.release();

            var frame =
                    new Frame(
                            0,
                            new CVMat(),
                            new CVMat(image),
                            FrameThresholdType.GREYSCALE,
                            new FrameStaticProperties(width, height, 0, calibration));
            try (var result = pipeline.run(frame, QuirkyCamera.DefaultCamera)) {
                var cameraPose = result.multiTagResult.orElseThrow().estimatedPose.best;
                assertEquals(0, cameraPose.getTranslation().getNorm(), 0.03, "Camera position");
                assertEquals(0, angleError(cameraPose.getRotation()), 0.03, "Camera orientation");
                assertEquals(tags.size(), result.targets.size());
                for (var target : result.targets) {
                    var expected = field.getTagPose(target.getFiducialId()).orElseThrow();
                    var actual = target.getBestCameraToTarget3d();
                    assertEquals(
                            0,
                            expected.getTranslation().getDistance(actual.getTranslation()),
                            0.03,
                            "Tag position");
                    assertEquals(
                            0,
                            angleError(expected.getRotation().relativeTo(actual.getRotation())),
                            0.05,
                            "Tag orientation");
                }
            }
        } finally {
            config.setFieldLayout(previousField);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "kTag1_640_480, kTag36h11",
        "kTag1_16h5_1280, kTag16h5",
        "kTag_corner_1280, kTag16h5"
    })
    public void testNapaMatchesUmich(TestUtils.ApriltagTestImages image, AprilTagFamily family) {
        var calibration =
                image == TestUtils.ApriltagTestImages.kTag1_640_480 ? lifeCam() : limelight();
        var umich = run(image, family, calibration, FiducialAlgorithm.Umich);
        var napa = run(image, family, calibration, FiducialAlgorithm.Napa);

        assertFalse(umich.isEmpty());
        assertEquals(umich.size(), napa.size());
        for (int i = 0; i < umich.size(); i++) {
            var expected = umich.get(i);
            var actual = napa.get(i);
            assertEquals(expected.id(), actual.id());
            // Worst measured differences on these images: 0.38 px, 1.1% of distance, 0.03 rad.
            for (int k = 0; k < 4; k++) {
                var a = expected.corners().get(k);
                var b = actual.corners().get(k);
                assertEquals(a.x, b.x, 0.5, "corner " + k + " of tag " + expected.id());
                assertEquals(a.y, b.y, 0.5, "corner " + k + " of tag " + expected.id());
            }
            var translation = expected.bestPose().getTranslation();
            assertEquals(
                    0,
                    translation.getDistance(actual.bestPose().getTranslation()),
                    0.02 * translation.getNorm(),
                    "translation of tag " + expected.id());
            // Planar pose ambiguity can flip best vs alt pose on small corner differences.
            var rotation = actual.bestPose().getRotation();
            var bestError = angleError(expected.bestPose().getRotation().relativeTo(rotation));
            var altError = angleError(expected.altPose().getRotation().relativeTo(rotation));
            assertEquals(
                    0,
                    Math.min(Math.abs(bestError), Math.abs(altError)),
                    0.05,
                    "rotation of tag " + expected.id());
        }
    }

    @Test
    public void testNapaSwitchingAlgorithmsAndFamilies() {
        var image36h11 = TestUtils.ApriltagTestImages.kTag1_640_480;
        var image16h5 = TestUtils.ApriltagTestImages.kTag_corner_1280;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().solvePNPEnabled = true;
            for (var algorithm :
                    List.of(
                            FiducialAlgorithm.Napa,
                            FiducialAlgorithm.Aruco,
                            FiducialAlgorithm.Napa,
                            FiducialAlgorithm.Umich,
                            FiducialAlgorithm.Napa)) {
                var tags =
                        run(pipeline, image36h11, AprilTagFamily.kTag36h11, lifeCam(), algorithm);
                assertFalse(tags.isEmpty(), algorithm.toString());
                assertEquals(run(image36h11, AprilTagFamily.kTag36h11, lifeCam(), algorithm), tags);
            }

            // Run 36h11 first with the same calibration object, so the family change below
            // rebuilds the detector, which must be given the lens again.
            var calibration = limelight();
            run(pipeline, image16h5, AprilTagFamily.kTag36h11, calibration, FiducialAlgorithm.Napa);
            var tags16h5 =
                    run(
                            pipeline,
                            image16h5,
                            AprilTagFamily.kTag16h5,
                            calibration,
                            FiducialAlgorithm.Napa);
            assertFalse(tags16h5.isEmpty());
            assertEquals(
                    run(image16h5, AprilTagFamily.kTag16h5, calibration, FiducialAlgorithm.Napa),
                    tags16h5);
        }
    }

    @Test
    public void testNapaQualityFilter() {
        var image = TestUtils.ApriltagTestImages.kTag1_640_480;
        var family = AprilTagFamily.kTag36h11;
        try (var pipeline = new AprilTagPipeline()) {
            var settings = pipeline.getSettings();
            settings.decisionMargin = 0;
            assertFalse(run(pipeline, image, family, lifeCam(), FiducialAlgorithm.Napa).isEmpty());

            settings.decisionMargin = Integer.MAX_VALUE;
            assertTrue(run(pipeline, image, family, lifeCam(), FiducialAlgorithm.Napa).isEmpty());

            settings.decisionMargin = 0;
            settings.hammingDist = -1; // Rejects even clean (0-error) tags.
            assertTrue(run(pipeline, image, family, lifeCam(), FiducialAlgorithm.Napa).isEmpty());
        }
    }

    @Test
    public void testNapaMinTagSize() {
        // The tags in this image are 8 to 14 px across.
        var image = TestUtils.ApriltagTestImages.kRobots;
        var family = AprilTagFamily.kTag36h11;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().napaMinTagPx = 8;
            assertFalse(run(pipeline, image, family, null, FiducialAlgorithm.Napa).isEmpty());

            pipeline.getSettings().napaMinTagPx = 64;
            assertTrue(run(pipeline, image, family, null, FiducialAlgorithm.Napa).isEmpty());
        }
    }

    @Test
    public void testNapaCalibrationRemovedAndRestored() {
        var image = TestUtils.ApriltagTestImages.kTag_corner_1280;
        var family = AprilTagFamily.kTag16h5;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().solvePNPEnabled = true;
            var calibrated = run(pipeline, image, family, limelight(), FiducialAlgorithm.Napa);
            assertEquals(1, calibrated.size());

            var uncalibrated = run(pipeline, image, family, null, FiducialAlgorithm.Napa);
            assertEquals(run(image, family, null, FiducialAlgorithm.Napa), uncalibrated);
            assertNotEquals(calibrated.get(0).corners(), uncalibrated.get(0).corners());

            assertEquals(
                    calibrated, run(pipeline, image, family, limelight(), FiducialAlgorithm.Napa));
        }
    }

    @Test
    public void testNapaLensOnlyUsedForOpenCVCalibrations() {
        var image = TestUtils.ApriltagTestImages.kTag_corner_1280;
        var family = AprilTagFamily.kTag16h5;
        var uncalibrated = run(image, family, null, FiducialAlgorithm.Napa);
        try (var pipeline = new AprilTagPipeline()) {
            var legacyCalibration = limelight();
            assertNull(legacyCalibration.lensmodel);
            var legacy = run(pipeline, image, family, legacyCalibration, FiducialAlgorithm.Napa);
            var stereographic =
                    run(
                            pipeline,
                            image,
                            family,
                            withLensModel(
                                    legacyCalibration, CameraLensModel.LENSMODEL_STERIOGRAPHIC),
                            FiducialAlgorithm.Napa);
            var openCV =
                    run(
                            pipeline,
                            image,
                            family,
                            withLensModel(legacyCalibration, CameraLensModel.LENSMODEL_OPENCV),
                            FiducialAlgorithm.Napa);

            assertEquals(1, legacy.size());
            assertEquals(legacy.get(0).corners(), openCV.get(0).corners());
            assertEquals(uncalibrated.get(0).corners(), stereographic.get(0).corners());
            assertNotEquals(legacy.get(0).corners(), uncalibrated.get(0).corners());
        }
    }

    private static CameraCalibrationCoefficients lifeCam() {
        return TestUtils.get2020LifeCamCoeffs(false);
    }

    private static CameraCalibrationCoefficients limelight() {
        return TestUtils.getCoeffs(TestUtils.LIMELIGHT_480P_CAL_FILE, false);
    }

    private static CameraCalibrationCoefficients withLensModel(
            CameraCalibrationCoefficients cal, CameraLensModel model) {
        return new CameraCalibrationCoefficients(
                cal.resolution,
                cal.cameraIntrinsics,
                cal.distCoeffs,
                cal.calobjectWarp,
                cal.observations,
                cal.calobjectSize,
                cal.calobjectSpacing,
                model,
                cal.optimizationInputs);
    }

    private static List<Tag> run(
            TestUtils.ApriltagTestImages image,
            AprilTagFamily family,
            CameraCalibrationCoefficients calibration,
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
            CameraCalibrationCoefficients calibration,
            FiducialAlgorithm algorithm) {
        pipeline.getSettings().tagFamily = family;
        pipeline.getSettings().algorithm = algorithm;
        var tags = new ArrayList<Tag>();
        try (var frameProvider =
                new FileFrameProvider(
                        TestUtils.getApriltagImagePath(image, false),
                        TestUtils.WPI2020Image.FOV,
                        calibration)) {
            frameProvider.requestFrameThresholdType(pipeline.getThresholdType());
            try (var result = pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                for (var target : result.targets) {
                    tags.add(
                            new Tag(
                                    target.getFiducialId(),
                                    target.getTargetCorners(),
                                    target.getBestCameraToTarget3d(),
                                    target.getAltCameraToTarget3d()));
                }
            }
        }
        return tags;
    }

    private static double angleError(Rotation3d delta) {
        return Math.IEEEremainder(delta.getAngle(), 2 * Math.PI);
    }
}
