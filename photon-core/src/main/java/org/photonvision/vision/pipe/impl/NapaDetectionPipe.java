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
import org.photonvision.napa.NapaDetector;
import org.photonvision.vision.apriltag.AprilTagFamily;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.calibration.CameraLensModel;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.pipe.CVPipe;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.wpilib.vision.apriltag.AprilTagDetection;

public class NapaDetectionPipe
        extends CVPipe<Frame, List<AprilTagDetection>, AprilTagPipelineSettings> {
    private NapaDetector m_detector;
    private AprilTagFamily configuredFamily;
    private CameraCalibrationCoefficients configuredCalibration;

    @Override
    protected List<AprilTagDetection> process(Frame frame) {
        var image = frame.processedImage.getMat();
        if (image.empty()) return List.of();
        setCalibration(frame.frameStaticProperties.cameraCalibration);

        var detections =
                m_detector.detect(
                        image.dataAddr(),
                        image.cols(),
                        image.rows(),
                        (int) image.step1(0),
                        params.napaMinTagPx);

        var accepted = new ArrayList<AprilTagDetection>(detections.size());
        for (var detection : detections) {
            if (detection.decisionMargin() < params.decisionMargin) continue;
            if (detection.hamming() > params.hammingDist) continue;
            accepted.add(
                    new AprilTagDetection(
                            m_detector.getFamily(),
                            detection.id(),
                            detection.hamming(),
                            detection.decisionMargin(),
                            detection.homography(),
                            detection.centerX(),
                            detection.centerY(),
                            detection.corners()));
        }
        return accepted;
    }

    @Override
    public void setParams(AprilTagPipelineSettings settings) {
        if (configuredFamily != settings.tagFamily) {
            release();
            m_detector = new NapaDetector(settings.tagFamily.getNativeName());
            configuredFamily = settings.tagFamily;
        }
        m_detector.setThreads(settings.threads);

        super.setParams(settings);
    }

    private void setCalibration(CameraCalibrationCoefficients calibration) {
        if (calibration == configuredCalibration) return;
        configuredCalibration = calibration;

        // NAPA uses the lens to fit tag sides that distortion bends, but its corners stay in
        // raw pixels, so UmichPoseEstimatorPipe still undistorts them. NapaDetector only takes
        // OpenCV's lens model; legacy calibrations have a null lensmodel and are OpenCV's too.
        if (calibration != null
                && (calibration.lensmodel == null
                        || calibration.lensmodel == CameraLensModel.LENSMODEL_OPENCV)) {
            m_detector.setLens(
                    calibration.getIntrinsicsArr(),
                    calibration.getDistCoeffsArr(),
                    (int) calibration.resolution.width,
                    (int) calibration.resolution.height);
        } else {
            m_detector.clearLens();
        }
    }

    @Override
    public void release() {
        if (m_detector != null) {
            m_detector.close();
            m_detector = null;
        }
        configuredFamily = null;
        configuredCalibration = null;
    }
}
