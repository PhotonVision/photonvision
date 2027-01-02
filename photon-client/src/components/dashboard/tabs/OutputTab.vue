<script setup lang="ts">
import { useCameraSettingsStore } from "@/stores/settings/CameraSettingsStore";
import {
  type ActivePipelineSettings,
  PipelineType,
  RobotOffsetPointMode,
  ContourTargetOrientation,
  ContourTargetOffsetPointEdge
} from "@/types/PipelineTypes";

import { computed } from "vue";
import { RobotOffsetType } from "@/types/SettingTypes";
import { useStateStore } from "@/stores/StateStore";
import { useCustomBreakpoints } from "@/lib/Breakpoints";
const isTagPipeline = computed(() => useCameraSettingsStore().currentPipelineType === PipelineType.AprilTag);

const offsetMode = computed(() => useCameraSettingsStore().currentPipelineSettings.offsetRobotOffsetMode);

const formatPoint = ({ x, y }: { x: number; y: number }) => `(${x.toFixed(2)}°, ${y.toFixed(2)}°)`;

const offsetTable = computed<{ headers: string[]; rows: string[][] }>(() => {
  const settings = useCameraSettingsStore().currentPipelineSettings;
  if (offsetMode.value === RobotOffsetPointMode.Single) {
    return { headers: ["Offset Point"], rows: [[formatPoint(settings.offsetSinglePoint)]] };
  }
  return {
    headers: ["Point", "Offset", "Area"],
    rows: [
      ["First", formatPoint(settings.offsetDualPointA), `${settings.offsetDualPointAArea.toFixed(2)}%`],
      ["Second", formatPoint(settings.offsetDualPointB), `${settings.offsetDualPointBArea.toFixed(2)}%`]
    ]
  };
});

// TODO fix pipeline typing in order to fix this, the store settings call should be able to infer that only valid pipeline type settings are exposed based on pre-checks for the entire config section
// Defer reference to store access method
const currentPipelineSettings = computed<ActivePipelineSettings>(
  () => useCameraSettingsStore().currentPipelineSettings
);
const breakpoints = useCustomBreakpoints();
const mdAndDown = breakpoints.smallerOrEqual("md");

const interactiveCols = computed(() =>
  mdAndDown.value && (!useStateStore().sidebarFolded || useCameraSettingsStore().isDriverMode) ? 8 : 7
);
</script>

<template>
  <div class="flex flex-col gap-4">
    <pv-slider
      v-model="useCameraSettingsStore().currentPipelineSettings.outputMaximumTargets"
      label="Maximum Targets"
      tooltip="The maximum number of targets to display and send."
      :hidden="isTagPipeline"
      :min="1"
      :max="127"
      :step="1"
      :slider-cols="interactiveCols"
      @update:modelValue="
        (value: number) => useCameraSettingsStore().changeCurrentPipelineSetting({ outputMaximumTargets: value }, false)
      "
    />
    <pv-switch
      v-if="
        currentPipelineSettings.pipelineType === PipelineType.AprilTag &&
        useCameraSettingsStore().isCurrentVideoFormatCalibrated &&
        useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled
      "
      v-model="currentPipelineSettings.doMultiTarget"
      label="Do Multi-Target Estimation"
      tooltip="If enabled, all visible fiducial targets will be used to provide a single pose estimate from their combined model."
      :switch-cols="interactiveCols"
      :disabled="!isTagPipeline"
      @update:modelValue="
        (value: boolean | undefined) =>
          value !== undefined && useCameraSettingsStore().changeCurrentPipelineSetting({ doMultiTarget: value }, false)
      "
    />
    <pv-switch
      v-if="
        currentPipelineSettings.pipelineType === PipelineType.AprilTag &&
        useCameraSettingsStore().isCurrentVideoFormatCalibrated &&
        useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled
      "
      v-model="currentPipelineSettings.doSingleTargetAlways"
      label="Always Do Single-Target Estimation"
      tooltip="If disabled, visible fiducial targets used for multi-target estimation will not also be used for single-target estimation."
      :switch-cols="interactiveCols"
      :disabled="!isTagPipeline || !currentPipelineSettings.doMultiTarget"
      @update:modelValue="
        (value: boolean | undefined) =>
          value !== undefined &&
          useCameraSettingsStore().changeCurrentPipelineSetting({ doSingleTargetAlways: value }, false)
      "
    />
    <pv-select
      v-model="useCameraSettingsStore().currentPipelineSettings.contourTargetOffsetPointEdge"
      label="Target Offset Point"
      tooltip="Changes where the 'center' of the target is (used for calculating e.g. pitch and yaw)"
      :items="[
        { value: ContourTargetOffsetPointEdge.Center, name: 'Center' },
        { value: ContourTargetOffsetPointEdge.Top, name: 'Top' },
        { value: ContourTargetOffsetPointEdge.Bottom, name: 'Bottom' },
        { value: ContourTargetOffsetPointEdge.Left, name: 'Left' },
        { value: ContourTargetOffsetPointEdge.Right, name: 'Right' }
      ]"
      :select-cols="interactiveCols"
      @update:modelValue="
        (value: ContourTargetOffsetPointEdge) =>
          useCameraSettingsStore().changeCurrentPipelineSetting({ contourTargetOffsetPointEdge: value }, false)
      "
    />
    <pv-select
      v-if="!isTagPipeline"
      v-model="useCameraSettingsStore().currentPipelineSettings.contourTargetOrientation"
      label="Target Orientation"
      tooltip="Used to determine how to calculate target landmarks (e.g. the top, left, or bottom of the target)"
      :items="[
        { value: ContourTargetOrientation.Portrait, name: 'Portrait' },
        { value: ContourTargetOrientation.Landscape, name: 'Landscape' }
      ]"
      :select-cols="interactiveCols"
      @update:modelValue="
        (value: ContourTargetOrientation) =>
          useCameraSettingsStore().changeCurrentPipelineSetting({ contourTargetOrientation: value }, false)
      "
    />
    <pv-select
      v-model="useCameraSettingsStore().currentPipelineSettings.offsetRobotOffsetMode"
      label="Robot Offset Mode"
      tooltip="Used to add an arbitrary offset to the location of the targeting crosshair"
      :items="[
        { value: RobotOffsetPointMode.None, name: 'None' },
        { value: RobotOffsetPointMode.Single, name: 'Single Point' },
        { value: RobotOffsetPointMode.Dual, name: 'Dual Point' }
      ]"
      :select-cols="interactiveCols"
      @update:modelValue="
        (value: RobotOffsetPointMode) =>
          useCameraSettingsStore().changeCurrentPipelineSetting({ offsetRobotOffsetMode: value }, false)
      "
    />
    <template v-if="offsetMode !== RobotOffsetPointMode.None">
      <pv-table class="tabular-nums">
        <thead>
          <tr>
            <th v-for="header in offsetTable.headers" :key="header">{{ header }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, rowIndex) in offsetTable.rows" :key="rowIndex">
            <td v-for="(cell, cellIndex) in row" :key="cellIndex" class="text-center">{{ cell }}</td>
          </tr>
        </tbody>
      </pv-table>
      <div class="grid gap-3 sm:auto-cols-fr sm:grid-flow-col">
        <pv-button
          v-if="offsetMode === RobotOffsetPointMode.Single"
          size="sm"
          variant="primary"
          @click="useCameraSettingsStore().takeRobotOffsetPoint(RobotOffsetType.Single)"
        >
          Take Point
        </pv-button>
        <template v-else>
          <pv-button
            size="sm"
            variant="primary"
            @click="useCameraSettingsStore().takeRobotOffsetPoint(RobotOffsetType.DualFirst)"
          >
            Take First Point
          </pv-button>
          <pv-button
            size="sm"
            variant="primary"
            @click="useCameraSettingsStore().takeRobotOffsetPoint(RobotOffsetType.DualSecond)"
          >
            Take Second Point
          </pv-button>
        </template>
        <pv-button
          size="sm"
          variant="danger"
          @click="useCameraSettingsStore().takeRobotOffsetPoint(RobotOffsetType.Clear)"
        >
          Clear All Points
        </pv-button>
      </div>
    </template>
  </div>
</template>
