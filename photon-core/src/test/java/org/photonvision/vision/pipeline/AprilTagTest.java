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
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.wpilib.math.util.UnitConversions;

public class AprilTagTest {
    @BeforeEach
    public void setup() throws IOException {
        LoadJNI.loadLibraries();
        LoadJNI.forceLoad(LoadJNI.JNITypes.NAPA);
        ConfigProvider.getInstance().load();
    }

    @ParameterizedTest
    @EnumSource(names = {"Umich", "Napa"})
    public void testApriltagFacingCamera(FiducialAlgorithm algorithm) {
        Transform3d pose;
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().algorithm = algorithm;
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

    @ParameterizedTest
    @EnumSource(names = {"Umich", "Napa"})
    public void testApriltagDistorted(FiducialAlgorithm algorithm) {
        try (var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().algorithm = algorithm;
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
            settings.algorithm = FiducialAlgorithm.Napa;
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
        double tagDistance = UnitConversions.inchesToMeters(6.5) * focalLength / (markerSize - 1);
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

    @Test
    public void testNapaLensChange() {
        var family = AprilTagFamily.kTag16h5;
        var image = TestUtils.ApriltagTestImages.kTag_corner_1280;
        try (var calibration = TestUtils.getCoeffs(TestUtils.LIMELIGHT_480P_CAL_FILE, false);
                var pipeline = new AprilTagPipeline()) {
            pipeline.getSettings().algorithm = FiducialAlgorithm.Napa;
            var calibrated = napaCorners(pipeline, family, image, calibration);
            assertEquals(1, calibrated.size());

            // a new family makes a new detector, which needs the lens again
            napaCorners(pipeline, AprilTagFamily.kTag36h11, image, calibration);
            assertEquals(calibrated, napaCorners(pipeline, family, image, calibration));

            var uncalibrated = napaCorners(pipeline, family, image, null);
            assertNotEquals(calibrated, uncalibrated);
            assertEquals(calibrated, napaCorners(pipeline, family, image, calibration));
        }
    }

    @Test
    public void testNapaFitTagEdges() {
        try (var calibration = TestUtils.get2020LifeCamCoeffs(false);
                var pipeline = new AprilTagPipeline()) {
            var settings = pipeline.getSettings();
            settings.algorithm = FiducialAlgorithm.Napa;
            var image = TestUtils.ApriltagTestImages.kTag1_640_480;
            var plain = napaCorners(pipeline, AprilTagFamily.kTag36h11, image, calibration);
            assertEquals(1, plain.size());

            settings.napaFitTagEdges = true;
            var fitted = napaCorners(pipeline, AprilTagFamily.kTag36h11, image, calibration);
            assertEquals(1, fitted.size());
            assertNotEquals(plain, fitted);

            var other = TestUtils.ApriltagTestImages.kTag_corner_1280;
            assertEquals(
                    1, napaCorners(pipeline, AprilTagFamily.kTag16h5, other, calibration).size());

            assertEquals(
                    fitted, napaCorners(pipeline, AprilTagFamily.kTag36h11, image, calibration));
            settings.napaFitTagEdges = false;
            assertEquals(
                    plain, napaCorners(pipeline, AprilTagFamily.kTag36h11, image, calibration));
        }
    }

    private static List<List<Point>> napaCorners(
            AprilTagPipeline pipeline,
            AprilTagFamily family,
            TestUtils.ApriltagTestImages image,
            CameraCalibrationCoefficients calibration) {
        pipeline.getSettings().tagFamily = family;
        try (var frameProvider =
                new FileFrameProvider(
                        TestUtils.getApriltagImagePath(image, false),
                        TestUtils.WPI2020Image.FOV,
                        calibration)) {
            frameProvider.requestFrameThresholdType(pipeline.getThresholdType());
            try (var result = pipeline.run(frameProvider.get(), QuirkyCamera.DefaultCamera)) {
                return result.targets.stream().map(t -> t.getTargetCorners()).toList();
            }
        }
    }

    private static double angleError(Rotation3d delta) {
        return Math.IEEEremainder(delta.getAngle(), 2 * Math.PI);
    }
}
