/*
 * MIT License
 *
 * Copyright (c) PhotonVision
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package org.photonvision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.photonvision.estimation.TargetModel;
import org.photonvision.jni.LibraryLoader;
import org.photonvision.simulation.PhotonCameraSim;
import org.photonvision.simulation.SimCameraProperties;
import org.photonvision.simulation.VisionTargetSim;
import org.photonvision.targeting.MultiTargetPNPResult;
import org.photonvision.targeting.PhotonPipelineMetadata;
import org.photonvision.targeting.PhotonPipelineResult;
import org.photonvision.targeting.PhotonTrackedTarget;
import org.photonvision.targeting.PnpResult;
import org.photonvision.targeting.TargetCorner;
import org.wpilib.fields.Field;
import org.wpilib.fields.FieldTag;
import org.wpilib.hardware.hal.HAL;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.math.geometry.Quaternion;
import org.wpilib.math.geometry.Rotation2d;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.geometry.Translation3d;
import org.wpilib.math.linalg.MatBuilder;
import org.wpilib.math.linalg.VecBuilder;
import org.wpilib.math.util.Nat;
import org.wpilib.math.util.UnitConversions;
import org.wpilib.util.runtime.RuntimeLoader;

class PhotonPoseEstimatorTest {
    static Field aprilTags;
    @AutoClose final PhotonCameraInjector cameraOne = new PhotonCameraInjector();

    @BeforeAll
    public static void init() throws IOException {
        if (!LibraryLoader.loadWpiLibraries()) {
            fail();
        }
        RuntimeLoader.loadLibrary("photontargetingJNI");

        HAL.initialize();

        List<FieldTag> tagList = new ArrayList<>(2);
        tagList.add(new FieldTag(0, new Pose3d(3, 3, 3, new Rotation3d())));
        tagList.add(new FieldTag(1, new Pose3d(5, 5, 5, new Rotation3d())));
        double fieldLength = UnitConversions.feetToMeters(54.0);
        double fieldWidth = UnitConversions.feetToMeters(27.0);
        aprilTags =
                new Field("test", "test", "test", null, fieldLength, fieldWidth, "frc", tagList);
    }

    @AfterAll
    public static void teardown() {
        HAL.shutdown();
    }

    @Test
    void testLowestAmbiguityStrategy() {
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        11_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(1, 2, 3),
                                                new Rotation3d(1, 2, 3)),
                                        new Transform3d(
                                                new Translation3d(1, 2, 3),
                                                new Rotation3d(1, 2, 3)),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(4, 2, 3),
                                                new Rotation3d(0, 0, 0)),
                                        new Transform3d(
                                                new Translation3d(4, 2, 3),
                                                new Rotation3d(1, 5, 3)),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        9.0,
                                        -2.0,
                                        19.0,
                                        3.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(1, 2, 3),
                                                new Rotation3d(1, 2, 3)),
                                        new Transform3d(
                                                new Translation3d(1, 2, 3),
                                                new Rotation3d(1, 2, 3)),
                                        0.4,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator = new PhotonPoseEstimator(aprilTags, new Transform3d());

        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateLowestAmbiguityPose(cameraOne.result);
        Pose3d pose = estimatedPose.get().estimatedPose;

        assertEquals(11, estimatedPose.get().timestampSeconds);
        assertEquals(1, pose.getX(), .01);
        assertEquals(3, pose.getY(), .01);
        assertEquals(2, pose.getZ(), .01);
        // Only the chosen (lowest-ambiguity) target should be reported as used.
        assertEquals(1, estimatedPose.get().targetsUsed.size());
        assertEquals(1, estimatedPose.get().targetsUsed.get(0).getFiducialId());
    }

    @Test
    void testClosestToCameraHeightStrategy() {
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        4_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(0, 0, 0), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(1, 1, 1), new Rotation3d()),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2, 2, 2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(3, 3, 3), new Rotation3d()),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        9.0,
                                        -2.0,
                                        19.0,
                                        3.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(4, 4, 4), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(5, 5, 5), new Rotation3d()),
                                        0.4,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator =
                new PhotonPoseEstimator(
                        aprilTags, new Transform3d(new Translation3d(0, 0, 4), new Rotation3d()));

        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateClosestToCameraHeightPose(cameraOne.result);
        Pose3d pose = estimatedPose.get().estimatedPose;

        assertEquals(4, estimatedPose.get().timestampSeconds);
        assertEquals(4, pose.getX(), .01);
        assertEquals(4, pose.getY(), .01);
        assertEquals(0, pose.getZ(), .01);
        // Only the chosen target should be reported as used.
        assertEquals(1, estimatedPose.get().targetsUsed.size());
        assertEquals(1, estimatedPose.get().targetsUsed.get(0).getFiducialId());
    }

    @Test
    void closestToReferencePoseStrategy() {
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        17_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(0, 0, 0), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(1, 1, 1), new Rotation3d()),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2, 2, 2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(3, 3, 3), new Rotation3d()),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        9.0,
                                        -2.0,
                                        19.0,
                                        3.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2.2, 2.2, 2.2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(2, 1.9, 2.1), new Rotation3d()),
                                        0.4,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator =
                new PhotonPoseEstimator(
                        aprilTags, new Transform3d(new Translation3d(0, 0, 0), new Rotation3d()));

        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateClosestToReferencePose(
                        cameraOne.result, new Pose3d(1, 1, 1, new Rotation3d()));
        Pose3d pose = estimatedPose.get().estimatedPose;

        assertEquals(17, estimatedPose.get().timestampSeconds);
        assertEquals(1, pose.getX(), .01);
        assertEquals(1.1, pose.getY(), .01);
        assertEquals(.9, pose.getZ(), .01);
        // Only the chosen target should be reported as used.
        assertEquals(1, estimatedPose.get().targetsUsed.size());
        assertEquals(0, estimatedPose.get().targetsUsed.get(0).getFiducialId());
    }

    @Test
    void closestToLastPose() {
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        1_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(0, 0, 0), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(1, 1, 1), new Rotation3d()),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2, 2, 2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(3, 3, 3), new Rotation3d()),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        9.0,
                                        -2.0,
                                        19.0,
                                        3.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2.2, 2.2, 2.2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(2, 1.9, 2.1), new Rotation3d()),
                                        0.4,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator =
                new PhotonPoseEstimator(
                        aprilTags, new Transform3d(new Translation3d(0, 0, 0), new Rotation3d()));

        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateClosestToReferencePose(
                        cameraOne.result, new Pose3d(1, 1, 1, new Rotation3d()));
        Pose3d pose = estimatedPose.get().estimatedPose;

        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        7_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(0, 0, 0), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(1, 1, 1), new Rotation3d()),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2.1, 1.9, 2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(3, 3, 3), new Rotation3d()),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        9.0,
                                        -2.0,
                                        19.0,
                                        3.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2.4, 2.4, 2.2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(2, 1, 2), new Rotation3d()),
                                        0.4,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        estimatedPose = estimator.estimateClosestToReferencePose(cameraOne.result, pose);
        pose = estimatedPose.get().estimatedPose;

        assertEquals(7, estimatedPose.get().timestampSeconds);
        assertEquals(.9, pose.getX(), .01);
        assertEquals(1.1, pose.getY(), .01);
        assertEquals(1, pose.getZ(), .01);
        // Only the chosen target should be reported as used.
        assertEquals(1, estimatedPose.get().targetsUsed.size());
        assertEquals(0, estimatedPose.get().targetsUsed.get(0).getFiducialId());
    }

    @Test
    void pnpDistanceTrigSolve() {
        List<VisionTargetSim> simTargets =
                aprilTags.getTags().stream()
                        .map(
                                (FieldTag x) ->
                                        new VisionTargetSim(
                                                x.getPose(), TargetModel.kAprilTag36h11, x.getID()))
                        .toList();
        try (PhotonCameraSim cameraOneSim =
                new PhotonCameraSim(cameraOne, SimCameraProperties.PERFECT_90DEG())) {
            /* Compound Rolled + Pitched + Yaw */
            Transform3d compoundTestTransform =
                    new Transform3d(
                            -UnitConversions.inchesToMeters(12),
                            -UnitConversions.inchesToMeters(11),
                            3,
                            new Rotation3d(
                                    UnitConversions.degreesToRadians(37),
                                    UnitConversions.degreesToRadians(6),
                                    UnitConversions.degreesToRadians(60)));

            var estimator = new PhotonPoseEstimator(aprilTags, compoundTestTransform);

            /* this is the real pose of the robot base we test against */
            var realPose = new Pose3d(7.3, 4.42, 0, new Rotation3d(0, 0, 2.197));
            PhotonPipelineResult result =
                    cameraOneSim.process(
                            1,
                            realPose.transformBy(estimator.getRobotToCameraTransform()),
                            simTargets);
            var bestTarget = result.getBestTarget();
            assertNotNull(bestTarget);
            assertEquals(0, bestTarget.fiducialId);

            estimator.addHeadingData(
                    result.getTimestampSeconds(), realPose.getRotation().toRotation2d());
            var estimatedPose = estimator.estimatePnpDistanceTrigSolvePose(result);

            var pose = estimatedPose.get().estimatedPose;
            assertEquals(realPose.getX(), pose.getX(), .01);
            assertEquals(realPose.getY(), pose.getY(), .01);
            assertEquals(0.0, pose.getZ(), .01);
            // PNP_DISTANCE_TRIG_SOLVE uses only the best target.
            assertEquals(1, estimatedPose.get().targetsUsed.size());
            assertEquals(
                    bestTarget.getFiducialId(),
                    estimatedPose.get().targetsUsed.get(0).getFiducialId());

            /* Straight on */
            Transform3d straightOnTestTransform = new Transform3d(0, 0, 3, Rotation3d.ZERO);

            estimator.setRobotToCameraTransform(straightOnTestTransform);

            /* Pose to compare with */
            realPose = new Pose3d(4.81, 2.38, 0, new Rotation3d(0, 0, 2.818));
            result =
                    cameraOneSim.process(
                            1,
                            realPose.transformBy(estimator.getRobotToCameraTransform()),
                            simTargets);

            estimator.addHeadingData(
                    result.getTimestampSeconds(), realPose.getRotation().toRotation2d());
            estimatedPose = estimator.estimatePnpDistanceTrigSolvePose(result);

            pose = estimatedPose.get().estimatedPose;
            assertEquals(realPose.getX(), pose.getX(), .01);
            assertEquals(realPose.getY(), pose.getY(), .01);
            assertEquals(0.0, pose.getZ(), .01);
        }
    }

    @Test
    void averageBestPoses() {
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        20_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(2, 2, 2), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(1, 1, 1), new Rotation3d()),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))), // 1 1 1 ambig: .7
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(3, 3, 3), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(3, 3, 3), new Rotation3d()),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))), // 2 2 2 ambig .3
                                new PhotonTrackedTarget(
                                        9.0,
                                        -2.0,
                                        19.0,
                                        3.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(0, 0, 0), new Rotation3d()),
                                        new Transform3d(
                                                new Translation3d(2, 1.9, 2.1), new Rotation3d()),
                                        0.4,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))), // 3 3 3 ambig .4
                                // Non-fiducial target: must be skipped by the contributor loop and
                                // therefore must not appear in targetsUsed.
                                new PhotonTrackedTarget(
                                        0.0,
                                        0.0,
                                        0.0,
                                        0.0,
                                        -1,
                                        -1,
                                        -1,
                                        new Transform3d(),
                                        new Transform3d(),
                                        0.5,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator =
                new PhotonPoseEstimator(
                        aprilTags, new Transform3d(new Translation3d(0, 0, 0), new Rotation3d()));

        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateAverageBestTargetsPose(cameraOne.result);
        Pose3d pose = estimatedPose.get().estimatedPose;

        assertEquals(20, estimatedPose.get().timestampSeconds, .01);
        assertEquals(2.15, pose.getX(), .01);
        assertEquals(2.15, pose.getY(), .01);
        assertEquals(2.15, pose.getZ(), .01);
        // Only the three fiducial targets contributed; the non-fiducial fourth target is excluded.
        assertEquals(3, estimatedPose.get().targetsUsed.size());
        for (PhotonTrackedTarget t : estimatedPose.get().targetsUsed) {
            assertTrue(t.getFiducialId() != -1);
        }
    }

    @Test
    void closestToCameraHeightReturnsEmptyForNoFiducialTargets() {
        // A single non-fiducial target (fid = -1) should yield no estimate.
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        4_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        0.0,
                                        0.0,
                                        0.0,
                                        0.0,
                                        -1,
                                        -1,
                                        -1,
                                        new Transform3d(),
                                        new Transform3d(),
                                        0.5,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator =
                new PhotonPoseEstimator(
                        aprilTags, new Transform3d(new Translation3d(0, 0, 4), new Rotation3d()));

        assertFalse(estimator.estimateClosestToCameraHeightPose(cameraOne.result).isPresent());
    }

    @Test
    void closestToReferencePoseReturnsEmptyForNoFiducialTargets() {
        cameraOne.result =
                new PhotonPipelineResult(
                        0,
                        17_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        0.0,
                                        0.0,
                                        0.0,
                                        0.0,
                                        -1,
                                        -1,
                                        -1,
                                        new Transform3d(),
                                        new Transform3d(),
                                        0.5,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));

        PhotonPoseEstimator estimator =
                new PhotonPoseEstimator(
                        aprilTags, new Transform3d(new Translation3d(0, 0, 0), new Rotation3d()));

        assertFalse(
                estimator
                        .estimateClosestToReferencePose(
                                cameraOne.result, new Pose3d(1, 1, 1, new Rotation3d()))
                        .isPresent());
    }

    @Test
    void testMultiTagOnCoprocFallback() {
        PhotonCameraInjector camera = new PhotonCameraInjector();
        camera.result =
                new PhotonPipelineResult(
                        0,
                        11_000_000_000L,
                        1_100_000_000,
                        1024,
                        List.of(
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.0,
                                        4.0,
                                        0,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(1, 2, 3),
                                                new Rotation3d(1, 2, 3)),
                                        new Transform3d(
                                                new Translation3d(1, 2, 3),
                                                new Rotation3d(1, 2, 3)),
                                        0.7,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8))),
                                new PhotonTrackedTarget(
                                        3.0,
                                        -4.0,
                                        9.1,
                                        6.7,
                                        1,
                                        -1,
                                        -1,
                                        new Transform3d(
                                                new Translation3d(4, 2, 3),
                                                new Rotation3d(0, 0, 0)),
                                        new Transform3d(
                                                new Translation3d(4, 2, 3),
                                                new Rotation3d(1, 5, 3)),
                                        0.3,
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)),
                                        List.of(
                                                new TargetCorner(1, 2),
                                                new TargetCorner(3, 4),
                                                new TargetCorner(5, 6),
                                                new TargetCorner(7, 8)))));
        PhotonPoseEstimator estimator = new PhotonPoseEstimator(aprilTags, Transform3d.ZERO);

        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateCoprocMultiTagPose(camera.result);
        assertTrue(estimatedPose.isEmpty());

        estimatedPose = estimator.estimateLowestAmbiguityPose(camera.result);
        assertTrue(estimatedPose.isPresent());

        Pose3d pose = estimatedPose.get().estimatedPose;
        // Make sure values match what we'd expect for the LOWEST_AMBIGUITY strategy
        assertEquals(11, estimatedPose.get().timestampSeconds);
        assertEquals(1, pose.getX(), 1e-9);
        assertEquals(3, pose.getY(), 1e-9);
        assertEquals(2, pose.getZ(), 1e-9);
        // LOWEST_AMBIGUITY fallback should report only the single chosen target.
        assertEquals(1, estimatedPose.get().targetsUsed.size());
        assertEquals(1, estimatedPose.get().targetsUsed.get(0).getFiducialId());
    }

    @Test
    public void testConstrainedPnpOneTag() {
        var distortion = VecBuilder.fill(0, 0, 0, 0, 0, 0, 0, 0);
        var cameraMat =
                MatBuilder.fill(
                        Nat.N3(),
                        Nat.N3(),
                        399.37500000000006,
                        0,
                        319.5,
                        0,
                        399.16666666666674,
                        239.5,
                        0,
                        0,
                        1);

        /*
         * Ground truth:
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/rotation/q/w,0.
         * 31064262190452635
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/rotation/q/x,0.
         * 24478552235412665
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/rotation/q/y,-0.
         * 0836470779150917
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/rotation/q/z,0.
         * 914649865171567
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/translation/x,3.
         * 191446451763934
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/translation/y,4.
         * 44396966389316
         * 29.989279,NT:/photonvision/YOUR CAMERA
         * NAME/rawBytes/multitagResult/estimatedPose/best/translation/z,0.
         * 4995793771070878
         */
        List<TargetCorner> corners8 =
                List.of(
                        new TargetCorner(98.09875447066685, 331.0093220119495),
                        new TargetCorner(122.20226758624413, 335.50083894738486),
                        new TargetCorner(127.17118732489361, 313.81406314178633),
                        new TargetCorner(104.28543773760417, 309.6516557438994));

        var result =
                new PhotonPipelineResult(
                        new PhotonPipelineMetadata(10000, 2000, 1, 100),
                        List.of(
                                new PhotonTrackedTarget(
                                        0, 0, 0, 0, 8, 0, 0, null, null, 0, corners8, corners8)),
                        Optional.of(
                                new MultiTargetPNPResult(
                                        new PnpResult(
                                                new Transform3d(
                                                        // From ground truth
                                                        new Translation3d(
                                                                3.1665557336121353,
                                                                4.430673446050584,
                                                                0.48678786477534686),
                                                        new Rotation3d(
                                                                new Quaternion(
                                                                        0.3132532247418243,
                                                                        0.24722671090692333,
                                                                        -0.08413452932300695,
                                                                        0.9130568172784148))),
                                                0.1),
                                        new ArrayList<Short>(8))));

        final double camPitch = UnitConversions.degreesToRadians(30.0);
        final Transform3d kRobotToCam =
                new Transform3d(new Translation3d(0.5, 0.0, 0.5), new Rotation3d(0, -camPitch, 0));

        Field oldCrescendo =
                new Field(
                        "test",
                        "test",
                        "test",
                        null,
                        16.541,
                        8.211,
                        "frc",
                        List.of(
                                new FieldTag(
                                        8,
                                        new Pose3d(
                                                -0.0381,
                                                4.982717999999999,
                                                1.4511020000000001,
                                                new Rotation3d()))));

        PhotonPoseEstimator estimator = new PhotonPoseEstimator(oldCrescendo, kRobotToCam);

        var multiTagEstimate = estimator.estimateCoprocMultiTagPose(result);
        estimator.addHeadingData(result.getTimestampSeconds(), Rotation2d.ZERO);
        Optional<EstimatedRobotPose> estimatedPose =
                estimator.estimateConstrainedSolvepnpPose(
                        result,
                        cameraMat,
                        distortion,
                        multiTagEstimate.get().estimatedPose,
                        true,
                        0);
        Pose3d pose = estimatedPose.get().estimatedPose;
        assertEquals(3.58, pose.getX(), .01);
        assertEquals(4.13, pose.getY(), .01);
        assertEquals(0.0, pose.getZ(), .01);
    }

    private static class PhotonCameraInjector extends PhotonCamera {
        public PhotonCameraInjector() {
            super("Test");
        }

        PhotonPipelineResult result;

        @Override
        public List<PhotonPipelineResult> getAllUnreadResults() {
            return List.of(result);
        }

        @Override
        public PhotonPipelineResult getLatestResult() {
            return result;
        }
    }
}
