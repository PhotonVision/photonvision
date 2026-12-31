<script setup lang="ts">
import PhotonCalibrationVisualizer from "@/components/app/photon-calibration-visualizer.vue";

import type { CameraCalibrationResult, VideoFormat } from "@/types/SettingTypes";
import { WebsocketPipelineType } from "@/types/WebsocketDataTypes";
import { useCameraSettingsStore } from "@/stores/settings/CameraSettingsStore";
import { useStateStore } from "@/stores/StateStore";
import { computed, inject, ref, useTemplateRef, watch } from "vue";
import axios from "axios";
import {
  axiosPost,
  getCalibrationSummaryStatistics,
  getResolutionString,
  meanReprojectionError,
  parseJsonFile
} from "@/lib/PhotonUtils";
import IconImport from "~icons/mdi/import";
import IconExport from "~icons/mdi/export";
import IconEye from "~icons/mdi/eye";
import IconAlertCircleOutline from "~icons/mdi/alert-circle-outline";
import PhotonUncertaintyVisualizer from "@/components/app/photon-uncertainty-visualizer.vue";

const props = defineProps<{
  videoFormat: VideoFormat;
}>();

// While a calibration session is active this card only ever shows the pending calibration
const isCalibrating = computed(
  () => useCameraSettingsStore().currentCameraSettings.currentPipelineIndex === WebsocketPipelineType.Calib3d.valueOf()
);

// The full calibration (with observations) for this resolution.
const fetchedCalibration = ref<CameraCalibrationResult | null>(null);

const fetchCalibration = async () => {
  try {
    const response = await axios.get("settings/camera/getCalibration", {
      params: {
        cameraUniqueName: useCameraSettingsStore().currentCameraSettings.uniqueName,
        width: props.videoFormat.resolution.width,
        height: props.videoFormat.resolution.height
      }
    });
    fetchedCalibration.value = response.data;
  } catch {
    fetchedCalibration.value = null;
  }
};

watch(() => props.videoFormat.resolution, fetchCalibration, { immediate: true });

const confirmRemoveDialog = ref({ show: false, vf: props.videoFormat });

const removeCalibration = async (vf: VideoFormat) => {
  await axiosPost("calibration/remove", "delete a camera calibration", {
    cameraUniqueName: useCameraSettingsStore().currentCameraSettings.uniqueName,
    width: vf.resolution.width,
    height: vf.resolution.height
  });
};

const exportCalibration = useTemplateRef("exportCalibration");
const openExportCalibrationPrompt = () => {
  exportCalibration.value?.click();
};

const importCalibrationFromPhotonJson = useTemplateRef("importCalibrationFromPhotonJson");
const openUploadPhotonCalibJsonPrompt = () => {
  importCalibrationFromPhotonJson.value?.click();
};
const importCalibration = async () => {
  const files = importCalibrationFromPhotonJson.value?.files;
  if (!files?.length) return;
  const uploadedJson = files[0];

  const data = await parseJsonFile<CameraCalibrationResult>(uploadedJson);

  if (
    data.resolution.height !== props.videoFormat.resolution.height ||
    data.resolution.width !== props.videoFormat.resolution.width
  ) {
    useStateStore().showSnackbarMessage({
      color: "error",
      message: `The resolution of the calibration export doesn't match the current resolution ${props.videoFormat.resolution.height}x${props.videoFormat.resolution.width}`
    });
    return;
  }

  useCameraSettingsStore()
    .importCalibrationFromData({ calibration: data })
    .then(async (response) => {
      useStateStore().showSnackbarMessage({
        color: "success",
        message: response.data.text || response.data
      });
      // We need to refetch the calibration since the cache will be outdated
      await fetchCalibration();
    })
    .catch((error) => {
      if (error.response) {
        useStateStore().showSnackbarMessage({
          color: "error",
          message: error.response.data.text || error.response.data
        });
      } else if (error.request) {
        useStateStore().showSnackbarMessage({
          color: "error",
          message: "Error while trying to process the request! The backend didn't respond."
        });
      } else {
        useStateStore().showSnackbarMessage({
          color: "error",
          message: "An error occurred while trying to process the request."
        });
      }
    });
};

interface ObservationDetails {
  index: number;
  mean: number;
  numOutliers: number;
  numMissing: number;
}

type TabItem = {
  label: string;
  value: string;
};

const currentCalibrationCoeffs = computed<CameraCalibrationResult | undefined>(
  () => fetchedCalibration.value ?? useCameraSettingsStore().getCalibrationCoeffs(props.videoFormat.resolution)
);

const totalOutlierPoints = computed<number>(() =>
  observationDetails.value.reduce((sum, observation) => sum + observation.numOutliers, 0)
);

const totalObservationPoints = computed<number>(() => {
  const coefficients = currentCalibrationCoeffs.value;
  return coefficients
    ? Math.max(0, coefficients.calobjectSize.width - 1) *
        Math.max(0, coefficients.calobjectSize.height - 1) *
        (coefficients.numSnapshots ?? coefficients.observations?.length ?? 0)
    : 0;
});

const totalInlierPoints = computed<number>(() => totalObservationPoints.value - totalOutlierPoints.value);

const inlierRatioPercent = computed<string>(() => {
  const total = totalObservationPoints.value;
  if (total === 0) return "0.00";
  return ((totalInlierPoints.value / total) * 100).toFixed(2);
});

const observationDetails = computed<ObservationDetails[]>(() => {
  const coefficients = currentCalibrationCoeffs.value;
  if (!coefficients) return [];

  // Re-derive stats if they're missing
  if (coefficients.meanErrors !== undefined) {
    return coefficients.meanErrors.map((m, i) => ({
      index: i,
      mean: parseFloat(m.toFixed(2)),
      numOutliers: coefficients.numOutliers[i],
      numMissing: coefficients.numMissing[i]
    }));
  }

  return (
    coefficients.observations?.map((obs, i) => {
      const numMissing = obs.locationInImageSpace.filter((pt) => pt.x < 0 || pt.y < 0).length;
      return {
        index: i,
        mean: parseFloat(meanReprojectionError(obs).toFixed(2)),
        // Mirrors UICameraCalibrationCoefficients -- outliers exclude corners that were never detected
        numOutliers: obs.cornersUsed.filter((used) => !used).length - numMissing,
        numMissing
      };
    }) ?? []
  );
});

const summaryStatistics = computed(() => {
  const c = currentCalibrationCoeffs.value;
  return c ? getCalibrationSummaryStatistics(c) : undefined;
});
const formatStat = (value: number | undefined, unit: string): string =>
  value !== undefined ? (isNaN(value) ? "NaN" : value.toFixed(2) + unit) : "-";

const exportCalibrationURL = computed<string | undefined>(() =>
  props.videoFormat
    ? useCameraSettingsStore().getCalJSONUrl(inject("backendHost") as string, props.videoFormat.resolution)
    : undefined
);
const calibrationImageURL = (index: number) =>
  props.videoFormat
    ? useCameraSettingsStore().getCalImageUrl(
        inject<string>("backendHost") as string,
        props.videoFormat.resolution,
        index
      )
    : "";

const tab = ref(0);
const viewingImg = ref(0);
const tabItems: TabItem[] = [
  { label: "Details", value: "details" },
  { label: "Observations", value: "observations" },
  { label: "Uncertainty", value: "uncertainty" }
];
</script>

<template>
  <pv-card>
    <div>
      <div class="flex flex-wrap justify-between">
        <div class="w-full flex-1 p-0">
          <div class="text-base font-semibold text-xl">Calibration Details</div>
        </div>
        <div v-if="!isCalibrating" class="mr-2 flex items-center">
          <pv-button variant="passive" :icon="IconImport" block @click="openUploadPhotonCalibJsonPrompt"
            >Import</pv-button
          >
          <input
            ref="importCalibrationFromPhotonJson"
            type="file"
            accept=".json"
            style="display: none"
            @change="importCalibration"
          />
        </div>
        <div v-if="!isCalibrating" class="flex items-center">
          <pv-button
            variant="passive"
            :icon="IconExport"
            block
            :disabled="!currentCalibrationCoeffs"
            @click="openExportCalibrationPrompt"
          >
            Export
          </pv-button>
          <a
            ref="exportCalibration"
            style="color: black; text-decoration: none; display: none"
            :href="exportCalibrationURL"
            target="_blank"
          />
        </div>
      </div>
    </div>

    <div class="flex flex-row pt-0">
      <div class="w-1/3 p-0">
        <pv-tabs v-model="tab" :items="tabItems" class="mt-2" />
        <div class="pt-3">
          <div v-if="tab === 0">
            <pv-table style="width: 100%">
              <template #default>
                <tbody>
                  <tr>
                    <td>Camera</td>
                    <td>
                      {{ useCameraSettingsStore().currentCameraName }}
                    </td>
                  </tr>
                  <tr>
                    <td>Resolution</td>
                    <td>
                      {{ getResolutionString(videoFormat.resolution) }}
                    </td>
                  </tr>
                  <tr>
                    <td>Fx</td>
                    <td>
                      {{ currentCalibrationCoeffs?.cameraIntrinsics.data[0].toFixed(2) || 0.0 }}
                      px
                    </td>
                  </tr>
                  <tr>
                    <td>Fy</td>
                    <td>
                      {{ currentCalibrationCoeffs?.cameraIntrinsics.data[4].toFixed(2) || 0.0 }}
                      px
                    </td>
                  </tr>
                  <tr>
                    <td>Cx</td>
                    <td>
                      {{ currentCalibrationCoeffs?.cameraIntrinsics.data[2].toFixed(2) || 0.0 }}
                      px
                    </td>
                  </tr>
                  <tr>
                    <td>Cy</td>
                    <td>
                      {{ currentCalibrationCoeffs?.cameraIntrinsics.data[5].toFixed(2) || 0.0 }}
                      px
                    </td>
                  </tr>
                  <tr>
                    <td>Distortion</td>
                    <td>
                      {{ currentCalibrationCoeffs?.distCoeffs.data.map((it) => parseFloat(it.toFixed(3))) || [] }}
                    </td>
                  </tr>
                  <tr>
                    <td>Mean Error</td>
                    <td>{{ formatStat(summaryStatistics?.mean, "px") }}</td>
                  </tr>
                  <tr>
                    <td>Horizontal FOV</td>
                    <td>{{ formatStat(summaryStatistics?.horizontalFOV, "°") }}</td>
                  </tr>
                  <tr>
                    <td>Vertical FOV</td>
                    <td>{{ formatStat(summaryStatistics?.verticalFOV, "°") }}</td>
                  </tr>
                  <tr>
                    <td>Diagonal FOV</td>
                    <td>{{ formatStat(summaryStatistics?.diagonalFOV, "°") }}</td>
                  </tr>
                  <!-- Board warp, only shown for mrcal-calibrated cameras -->
                  <tr v-if="currentCalibrationCoeffs?.calobjectWarp?.length === 2">
                    <td>Board warp, X/Y</td>
                    <td>
                      {{
                        currentCalibrationCoeffs?.calobjectWarp?.map((it) => (it * 1000).toFixed(2) + " mm").join(" / ")
                      }}
                    </td>
                  </tr>
                  <tr>
                    <td>Inliers</td>
                    <td>
                      <template v-if="currentCalibrationCoeffs">
                        {{ totalInlierPoints }} / {{ totalObservationPoints }} points ({{ inlierRatioPercent }}%)
                      </template>
                      <template v-else>-</template>
                    </td>
                  </tr>
                </tbody>
              </template>
            </pv-table>
          </div>
          <div v-else-if="tab === 1">
            <pv-data-table
              id="observations-table"
              style="width: 100%"
              :columns="[
                { header: 'Id', accessorKey: 'index' },
                { header: 'Mean Reprojection Error', accessorKey: 'mean' }
              ]"
              :data="observationDetails"
              item-value="index"
              show-expand
            >
              <template #item.data-table-expand="{ internalItem }">
                <pv-button
                  size="icon"
                  variant="text"
                  :class="
                    viewingImg === (internalItem as { index: number }).index
                      ? 'text-pv-button-active'
                      : 'text-pv-on-surface/70'
                  "
                  @click="viewingImg = (internalItem as { index: number }).index"
                >
                  <IconEye class="size-5" aria-hidden="true" />
                </pv-button>
              </template>
            </pv-data-table>
          </div>
          <div v-else-if="tab === 2" class="flex flex-col gap-3">
            <p>Calibration uncertainty, in pixels, looking out to infinity. Lower numbers are better.</p>
            <p>
              Uncertainty measures how sure we are about the pixel location that a ray entering our camera would fall
              onto. Lower numbers imply higher certainty. To decrease uncertainty, capture more varied pictures across
              the full field of view of your camera.
            </p>
            <p>
              A lower uncertainty doesn't necesarrily mean that the calibration is more accurate -- just that our solver
              had more information that seemed to correspond. Confounding factors (like incorrect square size) can still
              lead to inaccurate results.
            </p>
            <p>
              For more information, review
              <a
                href="https://mrcal.secretsauce.net/uncertainty.html"
                target="_blank"
                class="text-pv-primary underline"
              >
                Mrcal's uncertainty documentation
              </a>
            </p>
          </div>
        </div>
      </div>
      <div class="w-2/3 p-0 pl-6">
        <div class="flex h-full items-center justify-center p-0">
          <div v-if="!currentCalibrationCoeffs">
            <pv-alert
              class="pt-3 pb-3"
              color="primary"
              text="The selected video format has not been calibrated."
              :icon="IconAlertCircleOutline"
            />
          </div>
          <Suspense v-else-if="tab === 0">
            <!-- Allows us to import three js when it's actually needed  -->
            <PhotonCalibrationVisualizer
              :camera-unique-name="useCameraSettingsStore().currentCameraSettings.uniqueName"
              :resolution="props.videoFormat.resolution"
              title="Camera to Board Transforms"
            />
            <template #fallback>Loading...</template>
          </Suspense>
          <!-- <Suspense v-else-if="tab === 'uncertainty'" style="display: flex; justify-content: center; width: 100%"> -->
          <PhotonUncertaintyVisualizer
            v-else-if="tab === 2"
            :camera-unique-name="useCameraSettingsStore().currentCameraSettings.uniqueName"
            :resolution="props.videoFormat.resolution"
            title="Camera reprojection uncertainty"
          />
          <!-- <template #fallback>Loading...</template> -->
          <!-- </Suspense> -->
          <div v-else style="display: flex; justify-content: center; width: 100%">
            <img :src="calibrationImageURL(viewingImg)" alt="observation image" class="max-h-full max-w-full py-2" />
          </div>
        </div>
      </div>
    </div>
  </pv-card>

  <pv-delete-modal
    v-model="confirmRemoveDialog.show"
    :width="500"
    title="Delete Calibration"
    :description="`Are you sure you want to delete the calibration for '${confirmRemoveDialog.vf.resolution.width}x${confirmRemoveDialog.vf.resolution.height}'? This action cannot be undone.`"
    :on-confirm="() => removeCalibration(confirmRemoveDialog.vf)"
  />
</template>
