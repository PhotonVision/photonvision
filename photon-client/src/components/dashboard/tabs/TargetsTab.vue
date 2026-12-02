<script setup lang="ts">
import { useCameraSettingsStore } from "@/stores/settings/CameraSettingsStore";
import { type ActivePipelineSettings, PipelineType } from "@/types/PipelineTypes";
import { useStateStore } from "@/stores/StateStore";
import { angleModulus, toDeg } from "@/lib/MathUtils";
import { computed } from "vue";
// TODO fix pipeline typing in order to fix this, the store settings call should be able to infer that only valid pipeline type settings are exposed based on pre-checks for the entire config section
// Defer reference to store access method
const currentPipelineSettings = computed<ActivePipelineSettings>(
  () => useCameraSettingsStore().currentPipelineSettings
);

const targetRowHeight = 32;
const maxReservedTargetRows = 5;

const displayedTargets = computed(() => {
  const targets = useStateStore().currentPipelineResults?.targets ?? [];
  return targets.slice(0, currentPipelineSettings.value.outputMaximumTargets);
});

const reservedTargetRowCount = computed(() =>
  Math.min(maxReservedTargetRows, currentPipelineSettings.value.outputMaximumTargets)
);

const placeholderTargetRowCount = computed(() =>
  Math.max(0, reservedTargetRowCount.value - Math.max(1, displayedTargets.value.length))
);

const calculateStdDev = (values: number[]): number => {
  if (values.length < 2) return 0;

  // Use mean of cosine/sine components to handle angle wrapping
  const cosines = values.map((it) => Math.cos(it));
  const sines = values.map((it) => Math.sin(it));
  const cosmean = cosines.reduce((sum, number) => sum + number, 0) / values.length;
  const sinmean = sines.reduce((sum, number) => sum + number, 0) / values.length;

  // Borrowed from WPILib's Rotation2d
  const hypot = Math.hypot(cosmean, sinmean);
  const mean = hypot > 1e-6 ? Math.atan2(sinmean / hypot, cosmean / hypot) : 0;

  return Math.sqrt(values.map((x) => Math.pow(angleModulus(x - mean), 2)).reduce((a, b) => a + b) / values.length);
};
const resetCurrentBuffer = () => {
  // Need to clear the array in place
  if (useStateStore().currentMultitagBuffer) useStateStore().currentMultitagBuffer!.length = 0;
};
</script>

<template>
  <div>
    <div class="flex flex-wrap pb-4">
      <div
        class="target-table-wrapper"
        :style="{
          '--target-row-height': `${targetRowHeight}px`,
          '--target-row-count': currentPipelineSettings.outputMaximumTargets,
          overflowY: displayedTargets.length > 0 ? 'auto' : 'visible'
        }"
      >
        <pv-table class="tabular-nums">
          <template #default>
            <thead>
              <tr>
                <th
                  v-if="
                    currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
                    currentPipelineSettings.pipelineType === PipelineType.Aruco
                  "
                  class="text-pv-on-surface"
                >
                  Fiducial ID
                </th>
                <template v-if="currentPipelineSettings.pipelineType === PipelineType.ObjectDetection">
                  <th class="text-pv-on-surface">Class</th>
                  <th class="text-pv-on-surface">Confidence</th>
                </template>
                <template v-if="!useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled">
                  <th class="text-pv-on-surface">Pitch &theta;&deg;</th>
                  <th class="text-pv-on-surface">Yaw &theta;&deg;</th>
                  <th class="text-pv-on-surface">Skew &theta;&deg;</th>
                  <th class="text-pv-on-surface">Area %</th>
                </template>
                <template v-else>
                  <th class="text-pv-on-surface">X meters</th>
                  <th class="text-pv-on-surface">Y meters</th>
                  <th class="text-pv-on-surface">Z Angle &theta;&deg;</th>
                </template>
                <template
                  v-if="
                    (currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
                      currentPipelineSettings.pipelineType === PipelineType.Aruco) &&
                    useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled
                  "
                >
                  <th class="text-pv-on-surface">Ambiguity Ratio</th>
                </template>
              </tr>
            </thead>
            <tbody class="target-results-body">
              <tr v-for="(target, index) in displayedTargets" :key="index" class="text-pv-on-surface">
                <td
                  v-if="
                    currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
                    currentPipelineSettings.pipelineType === PipelineType.Aruco
                  "
                  class="text-center"
                >
                  <div class="cell-inner">{{ target.fiducialId }}</div>
                </td>
                <td
                  v-if="currentPipelineSettings.pipelineType === PipelineType.ObjectDetection"
                  class="text-pv-on-surface text-center"
                >
                  <div class="cell-inner">{{ useStateStore().currentPipelineResults?.classNames[target.classId] }}</div>
                </td>
                <td
                  v-if="currentPipelineSettings.pipelineType === PipelineType.ObjectDetection"
                  class="text-pv-on-surface text-center"
                >
                  <div class="cell-inner">{{ target.confidence.toFixed(2) }}</div>
                </td>
                <template v-if="!useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled">
                  <td class="text-center">
                    <div class="cell-inner">{{ target.pitch.toFixed(2) }}&deg;</div>
                  </td>
                  <td class="text-center">
                    <div class="cell-inner">{{ target.yaw.toFixed(2) }}&deg;</div>
                  </td>
                  <td class="text-center">
                    <div class="cell-inner">{{ target.skew.toFixed(2) }}&deg;</div>
                  </td>
                  <td class="text-center">
                    <div class="cell-inner">{{ target.area.toFixed(2) }}%</div>
                  </td>
                </template>
                <template v-else>
                  <td class="text-center">
                    <div class="cell-inner">{{ target.pose?.x.toFixed(3) }}&nbsp;m</div>
                  </td>
                  <td class="text-center">
                    <div class="cell-inner">{{ target.pose?.y.toFixed(3) }}&nbsp;m</div>
                  </td>
                  <td class="text-center">
                    <div class="cell-inner">{{ toDeg(target.pose?.angle_z || 0).toFixed(2) }}&deg;</div>
                  </td>
                </template>
                <template
                  v-if="
                    (currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
                      currentPipelineSettings.pipelineType === PipelineType.Aruco) &&
                    useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled
                  "
                >
                  <td class="text-center">
                    <div class="cell-inner">
                      {{ target.ambiguity >= 0 ? target.ambiguity.toFixed(2) : "(In Multi-Target)" }}
                    </div>
                  </td>
                </template>
              </tr>
              <tr v-if="displayedTargets.length === 0" class="placeholder-row">
                <td :colspan="10" class="text-pv-on-surface/60 text-center">
                  <div class="cell-inner">No targets detected</div>
                </td>
              </tr>
              <tr
                v-for="index in placeholderTargetRowCount"
                :key="`placeholder-${index}`"
                class="placeholder-row text-pv-on-surface"
              >
                <td
                  v-if="
                    currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
                    currentPipelineSettings.pipelineType === PipelineType.Aruco
                  "
                  class="text-center"
                >
                  <div class="cell-inner"></div>
                </td>
                <td
                  v-if="currentPipelineSettings.pipelineType === PipelineType.ObjectDetection"
                  class="text-pv-on-surface text-center"
                >
                  <div class="cell-inner"></div>
                </td>
                <td
                  v-if="currentPipelineSettings.pipelineType === PipelineType.ObjectDetection"
                  class="text-pv-on-surface text-center"
                >
                  <div class="cell-inner"></div>
                </td>
                <template v-if="!useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled">
                  <td class="text-center"><div class="cell-inner"></div></td>
                  <td class="text-center"><div class="cell-inner"></div></td>
                  <td class="text-center"><div class="cell-inner"></div></td>
                  <td class="text-center"><div class="cell-inner"></div></td>
                </template>
                <template v-else>
                  <td class="text-center"><div class="cell-inner"></div></td>
                  <td class="text-center"><div class="cell-inner"></div></td>
                  <td class="text-center"><div class="cell-inner"></div></td>
                </template>
                <template
                  v-if="
                    (currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
                      currentPipelineSettings.pipelineType === PipelineType.Aruco) &&
                    useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled
                  "
                >
                  <td class="text-center">
                    <div class="cell-inner"></div>
                  </td>
                </template>
              </tr>
            </tbody>
          </template>
        </pv-table>
      </div>
    </div>
    <div
      v-if="
        (currentPipelineSettings.pipelineType === PipelineType.AprilTag ||
          currentPipelineSettings.pipelineType === PipelineType.Aruco) &&
        currentPipelineSettings.doMultiTarget &&
        useCameraSettingsStore().isCurrentVideoFormatCalibrated &&
        useCameraSettingsStore().currentPipelineSettings.solvePNPEnabled
      "
      class="w-full pr-3 pl-3"
    >
      <div class="text-pv-on-surface flex flex-wrap pb-4">
        <div class="m-0 p-0 pb-4" style="font-size: 16px">Multi-tag pose, field-to-camera</div>
        <pv-table>
          <template #default>
            <thead>
              <tr class="text-pv-on-surface">
                <th class="text-pv-on-surface">X meters</th>
                <th class="text-pv-on-surface">Y meters</th>
                <th class="text-pv-on-surface">Z meters</th>
                <th class="text-pv-on-surface">X Angle &theta;&deg;</th>
                <th class="text-pv-on-surface">Y Angle &theta;&deg;</th>
                <th class="text-pv-on-surface">Z Angle &theta;&deg;</th>
                <th class="text-pv-on-surface">Tags</th>
              </tr>
            </thead>
            <tbody v-show="useStateStore().currentPipelineResults?.multitagResult">
              <tr>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{ useStateStore().currentPipelineResults?.multitagResult?.bestTransform.x.toFixed(3) }}&nbsp;m
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{ useStateStore().currentPipelineResults?.multitagResult?.bestTransform.y.toFixed(3) }}&nbsp;m
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{ useStateStore().currentPipelineResults?.multitagResult?.bestTransform.z.toFixed(3) }}&nbsp;m
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      toDeg(useStateStore().currentPipelineResults?.multitagResult?.bestTransform.angle_x || 0).toFixed(
                        2
                      )
                    }}&deg;
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      toDeg(useStateStore().currentPipelineResults?.multitagResult?.bestTransform.angle_y || 0).toFixed(
                        2
                      )
                    }}&deg;
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      toDeg(useStateStore().currentPipelineResults?.multitagResult?.bestTransform.angle_z || 0).toFixed(
                        2
                      )
                    }}&deg;
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{ useStateStore().currentPipelineResults?.multitagResult?.fiducialIDsUsed }}
                  </div>
                </td>
              </tr>
            </tbody>
          </template>
        </pv-table>
      </div>
      <div class="text-pv-on-surface flex flex-col pb-4">
        <div class="m-0 p-0 pr-4 pb-4 text-sm">
          Multi-tag pose standard deviation over the last
          {{ useStateStore().currentMultitagBuffer?.length || "NaN" }}/100 samples
        </div>
        <pv-button variant="primary" class="mt-1 mb-4 w-fit" @click="resetCurrentBuffer">Reset Samples</pv-button>
        <pv-table>
          <template #default>
            <thead>
              <tr>
                <th class="text-pv-on-surface">X meters</th>
                <th class="text-pv-on-surface">Y meters</th>
                <th class="text-pv-on-surface">Z meters</th>
                <th class="text-pv-on-surface">X Angle &theta;&deg;</th>
                <th class="text-pv-on-surface">Y Angle &theta;&deg;</th>
                <th class="text-pv-on-surface">Z Angle &theta;&deg;</th>
              </tr>
            </thead>
            <tbody v-show="useStateStore().currentPipelineResults?.multitagResult">
              <tr>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      calculateStdDev(
                        useStateStore().currentMultitagBuffer?.map((v) => v.bestTransform.x) || []
                      ).toFixed(5)
                    }}&nbsp;m
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      calculateStdDev(
                        useStateStore().currentMultitagBuffer?.map((v) => v.bestTransform.y) || []
                      ).toFixed(5)
                    }}&nbsp;m
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      calculateStdDev(
                        useStateStore().currentMultitagBuffer?.map((v) => v.bestTransform.z) || []
                      ).toFixed(5)
                    }}&nbsp;m
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      calculateStdDev(
                        useStateStore().currentMultitagBuffer?.map((v) => toDeg(v.bestTransform.angle_x)) || []
                      ).toFixed(5)
                    }}&deg;
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      calculateStdDev(
                        useStateStore().currentMultitagBuffer?.map((v) => toDeg(v.bestTransform.angle_y)) || []
                      ).toFixed(5)
                    }}&deg;
                  </div>
                </td>
                <td class="text-pv-on-surface text-center">
                  <div class="cell-inner">
                    {{
                      calculateStdDev(
                        useStateStore().currentMultitagBuffer?.map((v) => toDeg(v.bestTransform.angle_z)) || []
                      ).toFixed(5)
                    }}&deg;
                  </div>
                </td>
              </tr>
            </tbody>
          </template>
        </pv-table>
      </div>
    </div>
  </div>
</template>

<style scoped>
th {
  padding-left: 8px !important;
  padding-right: 8px !important;
}

.target-table-wrapper {
  width: 100%;
  max-height: calc(52px + var(--target-row-height) * var(--target-row-count));
  overflow-y: auto;
}

.cell-inner {
  height: calc(var(--target-row-height, 32px) - 1px);
  display: flex;
  align-items: center;
  justify-content: center;
  white-space: nowrap;
  overflow: hidden;
}

.placeholder-row td {
  border-color: transparent;
}

.pv-table {
  /* Rows must match the height the wrapper budgets per target, or the list scrolls with nothing to scroll to */
  --pv-table-row-height: var(--target-row-height, 32px);
  width: 100%;
  font-size: 1rem !important;

  thead {
    tr {
      th {
        font-size: 1rem !important;
      }
    }
  }
  tbody {
    tr {
      td {
        padding: 0 !important;
        font-size: 1rem !important;
      }
    }
  }

  ::-webkit-scrollbar {
    width: 0;
    height: 0.55em;
    border-radius: 5px;
  }

  ::-webkit-scrollbar-track {
    -webkit-box-shadow: inset 0 0 6px rgba(0, 0, 0, 0.3);
    border-radius: 10px;
  }

  ::-webkit-scrollbar-thumb {
    background-color: var(--color-pv-accent);
    border-radius: 10px;
  }
}
</style>
