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

package org.photonvision.vision.pipe.impl;

import java.util.ArrayList;
import java.util.List;
import org.opencv.core.Mat;
import org.photonvision.vision.apriltag.AprilTagFamily;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.pipe.impl.AprilTagPoseEstimatorPipe.AprilTagPoseEstimatorPipeParams;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.wpilib.vision.apriltag.AprilTagDetection;
import org.wpilib.vision.apriltag.AprilTagDetector;
import org.wpilib.vision.apriltag.AprilTagPoseEstimate;
import org.wpilib.vision.apriltag.AprilTagPoseEstimator.Config;

public class UmichDetectionPipe
        extends AprilTagDetectionPipe<UmichDetectionPipe.UmichDetectionPipeParams> {
    private final AprilTagPoseEstimatorPipe poseEstimator = new AprilTagPoseEstimatorPipe();
    private AprilTagDetector m_detector = new AprilTagDetector();

    private float decisionMargin = Float.NEGATIVE_INFINITY;
    private int maxHamming = Integer.MAX_VALUE;

    public UmichDetectionPipe() {
        m_detector.addFamily("tag16h5");
        m_detector.addFamily("tag36h11");
    }

    @Override
    public void configure(AprilTagPipelineSettings settings) {
        var config = new AprilTagDetector.Config();
        config.numThreads = settings.threads;
        config.refineEdges = settings.refineEdges;
        config.quadSigma = (float) settings.blur;
        config.quadDecimate = settings.decimate;

        var quadParams = new AprilTagDetector.QuadThresholdParameters();
        // Increasing minClusterPixels from the old WPILib default of 5 causes detection
        // problems when decimate > 1.
        quadParams.minClusterPixels = 5;
        // Keep the 2025 defaults so upstream changes don't alter detector behavior.
        quadParams.maxNumMaxima = 10;
        quadParams.criticalAngle = 45 * Math.PI / 180.0;
        quadParams.maxLineFitMSE = 10.0f;
        quadParams.minWhiteBlackDiff = 5;
        quadParams.deglitch = false;

        setParams(new UmichDetectionPipeParams(settings.tagFamily, config, quadParams));
        decisionMargin = settings.decisionMargin;
        maxHamming = settings.hammingDist;
    }

    @Override
    public void configurePoseEstimator(
            AprilTagPipelineSettings settings,
            CameraCalibrationCoefficients calibration,
            double tagWidth) {
        var cameraMatrix = calibration.getCameraIntrinsicsMat();
        var cx = cameraMatrix.get(0, 2)[0];
        var cy = cameraMatrix.get(1, 2)[0];
        var fx = cameraMatrix.get(0, 0)[0];
        var fy = cameraMatrix.get(1, 1)[0];
        poseEstimator.setParams(
                new AprilTagPoseEstimatorPipeParams(
                        new Config(tagWidth, fx, fy, cx, cy), calibration, settings.numIterations));
    }

    @Override
    public CVPipeResult<AprilTagPoseEstimate> estimatePose(AprilTagDetection detection) {
        return poseEstimator.run(detection);
    }

    @Override
    protected List<AprilTagDetection> detect(Mat image) {
        if (m_detector == null) {
            throw new RuntimeException("Apriltag detector was released!");
        }

        var detections = m_detector.detect(image);
        if (detections == null || detections.length == 0) {
            return List.of();
        }

        var accepted = new ArrayList<AprilTagDetection>(detections.length);
        for (var detection : detections) {
            if (detection.getDecisionMargin() < decisionMargin) continue;
            if (detection.getHamming() > maxHamming) continue;
            accepted.add(detection);
        }
        return accepted;
    }

    @Override
    public void setParams(UmichDetectionPipeParams newParams) {
        if (this.params == null || !this.params.equals(newParams)) {
            m_detector.setConfig(newParams.detectorParams());
            m_detector.setQuadThresholdParameters(newParams.quadParams());

            m_detector.clearFamilies();
            m_detector.addFamily(newParams.family().getNativeName());
        }

        super.setParams(newParams);
    }

    @Override
    public void release() {
        m_detector.close();
        m_detector = null;
        poseEstimator.release();
    }

    public static record UmichDetectionPipeParams(
            AprilTagFamily family,
            AprilTagDetector.Config detectorParams,
            AprilTagDetector.QuadThresholdParameters quadParams) {}
}
