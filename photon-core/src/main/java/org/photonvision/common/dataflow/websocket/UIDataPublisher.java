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

package org.photonvision.common.dataflow.websocket;

import io.avaje.jsonb.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.photonvision.common.dataflow.CVPipelineResultConsumer;
import org.photonvision.common.dataflow.DataChangeService;
import org.photonvision.common.dataflow.events.OutgoingUIEvent;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;
import org.photonvision.vision.pipeline.result.CVPipelineResult;
import org.photonvision.vision.pipeline.result.CalibrationPipelineResult;
import org.photonvision.vision.pipeline.result.FocusPipelineResult;
import org.photonvision.vision.target.TrackedTarget;
import org.wpilib.math.geometry.Transform3d;

public class UIDataPublisher implements CVPipelineResultConsumer {
    private static final Logger logger = new Logger(UIDataPublisher.class, LogGroup.VisionModule);

    @Json
    public record MultitagData(
            Transform3d bestTransform, double bestReprojectionError, List<Short> fiducialIDsUsed) {}

    @Json
    public record PipelineResultData(
            long sequenceID,
            double fps,
            double latency,
            List<TrackedTarget.UiTargetData> targets,
            List<String> classNames) {}

    @Json
    public record PipelineResultDataWithMultitag(
            long sequenceID,
            double fps,
            double latency,
            List<TrackedTarget.UiTargetData> targets,
            List<String> classNames,
            MultitagData multitagResult) {}

    @Json
    public record PipelineResultDataWithFocus(
            long sequenceID,
            double fps,
            double latency,
            List<TrackedTarget.UiTargetData> targets,
            List<String> classNames,
            double focus) {}

    @Json
    public record PipelineResultDataWithMultitagAndFocus(
            long sequenceID,
            double fps,
            double latency,
            List<TrackedTarget.UiTargetData> targets,
            List<String> classNames,
            MultitagData multitagResult,
            double focus) {}

    private final String uniqueName;
    private long lastUIResultUpdateTime = 0;

    public UIDataPublisher(String uniqueName) {
        this.uniqueName = uniqueName;
    }

    @Override
    public void accept(CVPipelineResult result) {
        long now = System.currentTimeMillis();

        // only update the UI at 10hz
        if (lastUIResultUpdateTime + 1000.0 / 10.0 > now) return;

        List<TrackedTarget.UiTargetData> uiTargets = new ArrayList<>(result.targets.size());

        // We don't actually need to send targets during calibration and it can take up a lot (up to
        // 1.2Mbps for 60 snapshots) of target results with no pitch/yaw/etc set
        if (!(result instanceof CalibrationPipelineResult)) {
            for (var t : result.targets) {
                uiTargets.add(t.toRecord());
            }
        }

        var multitagData =
                result.multiTagResult
                        .map(
                                multitag ->
                                        new MultitagData(
                                                multitag.estimatedPose.best,
                                                multitag.estimatedPose.bestReprojErr,
                                                multitag.fiducialIDsUsed))
                        .orElse(null);
        var focus =
                result instanceof FocusPipelineResult focusResult
                        ? focusResult.focus
                        : null;

        var pipelineResult =
                multitagData != null
                        ? focus != null
                                ? new PipelineResultDataWithMultitagAndFocus(
                                        result.sequenceID,
                                        result.fps,
                                        result.getLatencyMillis(),
                                        uiTargets,
                                        result.objectDetectionClassNames,
                                        multitagData,
                                        focus)
                                : new PipelineResultDataWithMultitag(
                                        result.sequenceID,
                                        result.fps,
                                        result.getLatencyMillis(),
                                        uiTargets,
                                        result.objectDetectionClassNames,
                                        multitagData)
                        : focus != null
                                ? new PipelineResultDataWithFocus(
                                        result.sequenceID,
                                        result.fps,
                                        result.getLatencyMillis(),
                                        uiTargets,
                                        result.objectDetectionClassNames,
                                        focus)
                                : new PipelineResultData(
                                        result.sequenceID,
                                        result.fps,
                                        result.getLatencyMillis(),
                                        uiTargets,
                                        result.objectDetectionClassNames);

        DataChangeService.getInstance()
                .publishEvent(
                        OutgoingUIEvent.wrappedOf(
                                "updatePipelineResult", Map.of(uniqueName, pipelineResult)));
        lastUIResultUpdateTime = now;
    }
}
