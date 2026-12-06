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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.photonvision.common.LoadJNI;
import org.photonvision.common.LoadJNI.JNITypes;
import org.photonvision.common.configuration.ConfigProvider;
import org.photonvision.common.dataflow.structures.Packet;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;
import org.photonvision.common.util.math.MathUtils;
import org.photonvision.estimation.TargetModel;
import org.photonvision.targeting.MultiTargetPNPResult;
import org.photonvision.vision.apriltag.AprilTagFamily;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.frame.FrameThresholdType;
import org.photonvision.vision.pipe.CVPipe;
import org.photonvision.vision.pipe.impl.ArucoDetectionPipe;
import org.photonvision.vision.pipe.impl.ArucoPoseEstimatorPipe;
import org.photonvision.vision.pipe.impl.CalculateFPSPipe;
import org.photonvision.vision.pipe.impl.MultiTargetPNPPipe;
import org.photonvision.vision.pipe.impl.MultiTargetPNPPipe.MultiTargetPNPPipeParams;
import org.photonvision.vision.pipe.impl.NapaDetectionPipe;
import org.photonvision.vision.pipe.impl.PoseEstimatorPipeParams;
import org.photonvision.vision.pipe.impl.UmichDetectionPipe;
import org.photonvision.vision.pipe.impl.UmichPoseEstimatorPipe;
import org.photonvision.vision.pipeline.result.CVPipelineResult;
import org.photonvision.vision.target.TrackedTarget;
import org.photonvision.vision.target.TrackedTarget.TargetCalculationParameters;
import org.wpilib.fields.Field;
import org.wpilib.math.geometry.CoordinateSystem;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.util.Units;
import org.wpilib.vision.apriltag.AprilTagDetection;
import org.wpilib.vision.apriltag.AprilTagPoseEstimate;

public class AprilTagPipeline extends CVPipeline<CVPipelineResult, AprilTagPipelineSettings> {
    private static final Logger logger = new Logger(AprilTagPipeline.class, LogGroup.VisionModule);

    private final UmichDetectionPipe umichDetectionPipe = new UmichDetectionPipe();
    private final ArucoDetectionPipe arucoDetectionPipe = new ArucoDetectionPipe();
    private final NapaDetectionPipe napaDetectionPipe = new NapaDetectionPipe();
    private boolean warnedNapaMissing;
    private final UmichPoseEstimatorPipe umichPoseEstimatorPipe = new UmichPoseEstimatorPipe();
    private final ArucoPoseEstimatorPipe arucoPoseEstimatorPipe = new ArucoPoseEstimatorPipe();
    private CVPipe<Frame, List<AprilTagDetection>, AprilTagPipelineSettings> detectionPipe;
    private CVPipe<AprilTagDetection, AprilTagPoseEstimate, PoseEstimatorPipeParams>
            poseEstimatorPipe;
    private final MultiTargetPNPPipe multiTagPNPPipe = new MultiTargetPNPPipe();
    private final CalculateFPSPipe calculateFPSPipe = new CalculateFPSPipe();

    private static final FrameThresholdType PROCESSING_TYPE = FrameThresholdType.GREYSCALE;

    public AprilTagPipeline() {
        super(PROCESSING_TYPE);
        settings = new AprilTagPipelineSettings();
    }

    public AprilTagPipeline(AprilTagPipelineSettings settings) {
        super(PROCESSING_TYPE);
        this.settings = settings;
    }

    @Override
    protected void setPipeParamsImpl() {
        // Sanitize thread count - not supported to have fewer than 1 threads.
        settings.threads = Math.max(1, settings.threads);

        var selectedDetectionPipe =
                switch (settings.algorithm) {
                    case Umich -> umichDetectionPipe;
                    case Aruco -> arucoDetectionPipe;
                    case Napa -> {
                        if (LoadJNI.hasLoaded(JNITypes.NAPA)) yield napaDetectionPipe;
                        if (!warnedNapaMissing) {
                            logger.warn(
                                    "NAPA's library isn't loaded, so this pipeline uses the UMich detector");
                            warnedNapaMissing = true;
                        }
                        yield umichDetectionPipe;
                    }
                };
        if (detectionPipe == napaDetectionPipe && selectedDetectionPipe != napaDetectionPipe) {
            napaDetectionPipe.release();
        }
        detectionPipe = selectedDetectionPipe;
        detectionPipe.setParams(settings);

        var calibration = frameStaticProperties.cameraCalibration;
        var cameraMatrix = calibration == null ? null : calibration.getCameraIntrinsicsMat();
        if (cameraMatrix == null || cameraMatrix.rows() == 0) {
            poseEstimatorPipe = null;
            return;
        }

        boolean isTag16h5 = settings.tagFamily == AprilTagFamily.kTag16h5;
        double tagWidth = Units.inchesToMeters(isTag16h5 ? 6 : 6.5);
        var tagModel = isTag16h5 ? TargetModel.kAprilTag16h5 : TargetModel.kAprilTag36h11;
        poseEstimatorPipe =
                switch (settings.algorithm) {
                    case Umich, Napa -> umichPoseEstimatorPipe;
                    case Aruco -> arucoPoseEstimatorPipe;
                };
        poseEstimatorPipe.setParams(
                new PoseEstimatorPipeParams(calibration, tagWidth, settings.numIterations));

        var field = ConfigProvider.getInstance().getConfig().getFieldLayout();
        multiTagPNPPipe.setParams(new MultiTargetPNPPipeParams(calibration, field, tagModel));
    }

    @Override
    protected CVPipelineResult process(Frame frame, AprilTagPipelineSettings settings) {
        if (frame.type != FrameThresholdType.GREYSCALE) {
            // We asked for a GREYSCALE frame, but didn't get one -- best we can do is give up.
            return new CVPipelineResult(frame.sequenceID, 0, 0, List.of(), frame);
        }

        var detectionResult = detectionPipe.run(frame);
        long pipeNanosElapsed = detectionResult.nanosElapsed;
        var detections = detectionResult.output;
        List<TrackedTarget> targetList = new ArrayList<>(detections.size());
        var targetParams =
                new TargetCalculationParameters(
                        false, null, null, null, null, frameStaticProperties);

        boolean solvePNP = settings.solvePNPEnabled && poseEstimatorPipe != null;
        if (!solvePNP || settings.doMultiTarget) {
            for (var detection : detections) {
                targetList.add(new TrackedTarget(detection, null, targetParams));
            }
        }

        Optional<MultiTargetPNPResult> multiTagResult = Optional.empty();
        if (solvePNP && settings.doMultiTarget) {
            var multiTagOutput = multiTagPNPPipe.run(targetList);
            pipeNanosElapsed += multiTagOutput.nanosElapsed;
            multiTagResult = multiTagOutput.output;
            targetList.forEach(TrackedTarget::release);
            targetList.clear();
        }

        if (solvePNP) {
            var multiTag = multiTagResult.orElse(null);
            var field = ConfigProvider.getInstance().getConfig().getFieldLayout();

            for (var detection : detections) {
                AprilTagPoseEstimate pose = null;
                if (settings.doSingleTargetAlways
                        || multiTag == null
                        || !multiTag.fiducialIDsUsed.contains((short) detection.getId())) {
                    var poseResult = poseEstimatorPipe.run(detection);
                    pipeNanosElapsed += poseResult.nanosElapsed;
                    pose = poseResult.output;
                }
                if (pose == null && multiTag != null) {
                    pose = estimatePoseFromField(detection.getId(), multiTag, field);
                }

                var target = new TrackedTarget(detection, pose, targetParams);
                target.setBestCameraToTarget3d(
                        MathUtils.convertOpenCVtoPhotonTransform(target.getBestCameraToTarget3d()));
                target.setAltCameraToTarget3d(
                        MathUtils.convertOpenCVtoPhotonTransform(target.getAltCameraToTarget3d()));
                targetList.add(target);
            }
        }

        if (targetList.size() > Packet.MAX_ARRAY_LEN) {
            logger.error(
                    "We have "
                            + targetList.size()
                            + " targets! Arbitrarily dropping some on the floor");
            targetList = targetList.subList(0, Packet.MAX_ARRAY_LEN);
        }

        var fps = calculateFPSPipe.run(null).output;
        return new CVPipelineResult(
                frame.sequenceID, pipeNanosElapsed, fps, targetList, multiTagResult, frame);
    }

    private static AprilTagPoseEstimate estimatePoseFromField(
            int tagId, MultiTargetPNPResult multiTag, Field field) {
        var tagPose = field.getTagPose(tagId);
        if (tagPose.isEmpty()) return null;

        var camToTag =
                new Transform3d(new Pose3d().plus(multiTag.estimatedPose.best), tagPose.get());
        // Match the UMich pose estimator's convention: EDN with tag Z pointing inward.
        // TrackedTarget reverses the tag Z correction when it builds the OpenCV pose.
        var detectorPose =
                MathUtils.convertApriltagtoOpenCV(
                        CoordinateSystem.convert(
                                camToTag, CoordinateSystem.NWU(), CoordinateSystem.EDN()));
        return new AprilTagPoseEstimate(detectorPose, detectorPose, 0, 0);
    }

    @Override
    public void release() {
        umichDetectionPipe.release();
        napaDetectionPipe.release();
        arucoDetectionPipe.release();
        umichPoseEstimatorPipe.release();
        arucoPoseEstimatorPipe.release();
        multiTagPNPPipe.release();
        calculateFPSPipe.release();
        super.release();
    }
}
