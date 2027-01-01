<script setup lang="ts">
import { useCameraSettingsStore } from "@/stores/settings/CameraSettingsStore";
import { computed, inject, ref } from "vue";
import { useStateStore } from "@/stores/StateStore";
import {
  PlaceholderCameraSettings,
  PVUsbCamera,
  PVCSICamera,
  PVFileCamera,
  type PVCameraInfo,
  type Resolution,
  type UiCameraConfiguration
} from "@/types/SettingTypes";
import type { WebsocketCameraSettingsUpdate } from "@/types/WebsocketDataTypes";
import { axiosPost, getResolutionString } from "@/lib/PhotonUtils";
import PhotonCameraStream from "@/components/app/photon-camera-stream.vue";

import IconTrashCanOutline from "~icons/mdi/trash-can-outline";
import IconClose from "~icons/mdi/close";
import IconInformationOutline from "~icons/mdi/information-outline";
import IconVideoOffOutline from "~icons/mdi/video-off-outline";
import IconUsb from "~icons/mdi/usb";
import IconCancel from "~icons/mdi/cancel";
import IconMinus from "~icons/mdi/minus";
import IconPlus from "~icons/mdi/plus";
import IconOpenInNew from "~icons/mdi/open-in-new";

const backendHostname = inject<string>("backendHostname");
const formatUrl = (port: number) => `http://${backendHostname}:${port}/stream.mjpg`;

const activatingModule = ref(false);
const activateModule = async (module: WebsocketCameraSettingsUpdate) => {
  if (activatingModule.value || module.cameraQuirks.quirks.CompletelyBroken) return;
  activatingModule.value = true;

  await axiosPost("utils/activateMatchedCamera", "activate a matched camera", {
    cameraUniqueName: module.uniqueName
  });
  activatingModule.value = false;
};

const assigningCamera = ref(false);
const assignCamera = async (cameraInfo: PVCameraInfo) => {
  if (assigningCamera.value || cameraCompletelyBroken(cameraInfo)) return;
  assigningCamera.value = true;

  const payload = {
    cameraInfo: cameraInfo
  };

  await axiosPost("utils/assignUnmatchedCamera", "assign an unmatched camera", payload);
  assigningCamera.value = false;
};

const deactivatingModule = ref(false);
const deactivateModule = async (cameraUniqueName: string) => {
  if (deactivatingModule.value) return;
  deactivatingModule.value = true;
  await axiosPost("utils/unassignCamera", "unassign a camera", { cameraUniqueName: cameraUniqueName });
  deactivatingModule.value = false;
};

const confirmDeleteDialog = ref({ show: false, nickname: "", cameraUniqueName: "" });
const deletingCamera = ref<string | null>(null);

const deleteThisCamera = async (cameraUniqueName: string) => {
  if (deletingCamera.value) return;
  deletingCamera.value = cameraUniqueName;
  if (await axiosPost("utils/nukeOneCamera", "delete a camera", { cameraUniqueName: cameraUniqueName })) {
    const cameraStore = useCameraSettingsStore();
    delete cameraStore.cameras[cameraUniqueName];
    if (useStateStore().currentCameraUniqueName === cameraUniqueName) {
      useStateStore().currentCameraUniqueName =
        Object.keys(cameraStore.cameras)[0] ?? PlaceholderCameraSettings.uniqueName;
    }
  }
  deletingCamera.value = null;
};

const cameraConnected = (uniquePath: string | undefined): boolean => {
  if (!uniquePath) return false;
  return useStateStore().vsmState.allConnectedCameras.find((camera) => camera.uniquePath === uniquePath) !== undefined;
};

const cameraCompletelyBroken = (camera: PVCameraInfo): boolean =>
  useStateStore().vsmState.completelyBrokenCameraUniquePaths.includes(camera.uniquePath);

const unmatchedCameras = computed(() => {
  const activeVmPaths = Object.values(useCameraSettingsStore().cameras).map(
    (camera) => camera.matchedCameraInfo.uniquePath
  );
  const disabledVmPaths = useStateStore().vsmState.disabledConfigs.map((config) => config.matchedCameraInfo.uniquePath);

  return useStateStore().vsmState.allConnectedCameras.filter(
    (camera) => !activeVmPaths.includes(camera.uniquePath) && !disabledVmPaths.includes(camera.uniquePath)
  );
});

const activeVisionModules = computed(() =>
  Object.values(useCameraSettingsStore().cameras)
    // Ignore placeholder camera
    .filter((camera) => camera !== PlaceholderCameraSettings)
    // Display connected cameras first
    .sort(
      (first, second) =>
        (cameraConnected(second.matchedCameraInfo.uniquePath) ? 1 : 0) -
        (cameraConnected(first.matchedCameraInfo.uniquePath) ? 1 : 0)
    )
);

const disabledVisionModules = computed(() => useStateStore().vsmState.disabledConfigs);

const cardClass = "flex flex-col gap-3";
const infoRowClass = "flex items-center justify-between gap-2";
const previewClass = "flex aspect-video w-full items-center justify-center overflow-hidden";

interface CameraConfigSummary {
  uniqueName: string;
  pipelines: string[];
  currentPipeline?: number;
  calibrations: Resolution[];
  streamPorts?: { input: number; output: number };
  mismatch: boolean;
}

const summarizeActive = (module: UiCameraConfiguration): CameraConfigSummary => {
  const connected = cameraConnected(module.matchedCameraInfo.uniquePath);
  return {
    uniqueName: module.uniqueName,
    pipelines: module.pipelineNicknames,
    currentPipeline: module.currentPipelineIndex,
    calibrations: module.completeCalibrations.map((calibration) => calibration.resolution),
    streamPorts: connected ? { input: module.stream.inputPort, output: module.stream.outputPort } : undefined,
    mismatch: module.mismatch
  };
};

// The backend doesn't send the current pipeline for disabled cameras
const summarizeDisabled = (module: WebsocketCameraSettingsUpdate): CameraConfigSummary => ({
  uniqueName: module.uniqueName,
  pipelines: module.pipelineNicknames,
  calibrations: module.calibrations.map((calibration) => calibration.resolution),
  mismatch: false
});

const pluralize = (count: number, word: string) => `${count} ${word}${count === 1 ? "" : "s"}`;

const pipelineList = (summary: CameraConfigSummary) =>
  summary.pipelines.map((name, i) => (i === summary.currentPipeline ? `${name} (current)` : name)).join(", ");
const calibrationList = (summary: CameraConfigSummary) =>
  summary.calibrations.map((calibration) => getResolutionString(calibration)).join(", ") || "Not calibrated";

const openStream = (port: number | undefined) => {
  if (port !== undefined) window.open(formatUrl(port));
};

const viewingDetails = ref(false);
const viewingCamera = ref<[PVCameraInfo | null, boolean | null]>([null, null]);
const viewingConfig = ref<CameraConfigSummary | null>(null);
const setCameraView = (
  camera: PVCameraInfo | null,
  isConnected: boolean | null,
  config: CameraConfigSummary | null = null
) => {
  viewingDetails.value = camera !== null && isConnected !== null;
  viewingCamera.value = [camera, isConnected];
  viewingConfig.value = config;
};

/**
 * Find the PVCameraInfo currently occupying the same uniquePath as the the given module
 */
const getMatchedDevice = (info: PVCameraInfo | undefined): PVCameraInfo => {
  if (!info) {
    return {
      type: PVFileCamera,
      path: "",
      name: "",
      uniquePath: ""
    };
  }
  return (
    useStateStore().vsmState.allConnectedCameras.find((camera) => camera.uniquePath === info.uniquePath) || {
      type: PVFileCamera,
      path: "",
      name: "",
      uniquePath: ""
    }
  );
};
</script>

<template>
  <div class="p-3">
    <!-- Cards have 20rem min width, fill space with as many cols as fit -->
    <div class="grid grid-cols-[repeat(auto-fill,minmax(min(100%,20rem),1fr))] gap-3">
      <!-- Active modules -->
      <pv-card v-for="(module, index) in activeVisionModules" :key="`enabled-${module.uniqueName}`" :class="cardClass">
        <div
          v-if="cameraConnected(module.matchedCameraInfo.uniquePath)"
          :id="`stream-container-${index}`"
          :class="previewClass"
        >
          <photon-camera-stream
            :id="`output-camera-stream-${index}`"
            :camera-settings="module"
            stream-type="Processed"
          />
        </div>
        <div v-else :class="previewClass">
          <IconVideoOffOutline class="size-10 text-[#c5c5c5]" aria-hidden="true" />
        </div>
        <div class="text-sm">
          <div :class="infoRowClass">
            <div class="truncate text-base font-semibold" :title="module.nickname">{{ module.nickname }}</div>
            <pv-status-light v-if="module.cameraQuirks.quirks.CompletelyBroken" color="error"
              >Unsupported</pv-status-light
            >
            <pv-status-light v-else-if="!cameraConnected(module.matchedCameraInfo.uniquePath)" color="error"
              >Disconnected</pv-status-light
            >
            <pv-status-light v-else-if="module.mismatch" color="warning">Mismatch</pv-status-light>
            <pv-status-light v-else color="success">Active</pv-status-light>
          </div>
          <div :class="infoRowClass">
            <div class="truncate text-(--pv-on-surface-muted)">{{ module.matchedCameraInfo.name }}</div>
            <span
              v-if="
                cameraConnected(module.matchedCameraInfo.uniquePath) &&
                useStateStore().backendResults[module.uniqueName]
              "
              class="shrink-0 tabular-nums"
            >
              {{ Math.round(useStateStore().backendResults[module.uniqueName].fps) }} FPS
            </span>
          </div>
          <div class="truncate">
            {{ pluralize(module.pipelineNicknames.length, "pipeline") }} ·
            {{ pluralize(module.completeCalibrations.length, "calibration") }}
          </div>
        </div>
        <div class="mt-auto flex items-center gap-2">
          <pv-button
            size="sm"
            :icon="IconInformationOutline"
            class="flex-1"
            @click="
              setCameraView(
                module.matchedCameraInfo,
                cameraConnected(module.matchedCameraInfo.uniquePath),
                summarizeActive(module)
              )
            "
          >
            Details
          </pv-button>
          <pv-button
            variant="primary"
            size="sm"
            :icon="IconMinus"
            class="flex-1"
            :loading="deactivatingModule"
            @click="deactivateModule(module.uniqueName)"
          >
            Deactivate
          </pv-button>
          <pv-button
            variant="danger"
            size="icon"
            :icon="IconTrashCanOutline"
            aria-label="Delete"
            :loading="module.uniqueName === deletingCamera"
            @click="
              () =>
                (confirmDeleteDialog = {
                  show: true,
                  nickname: module.nickname,
                  cameraUniqueName: module.uniqueName
                })
            "
          />
        </div>
      </pv-card>

      <!-- Deactivated modules -->
      <pv-card v-for="module in disabledVisionModules" :key="`disabled-${module.uniqueName}`" :class="cardClass">
        <div :class="previewClass">
          <IconVideoOffOutline class="size-10 text-[#c5c5c5]" aria-hidden="true" />
        </div>
        <div class="text-sm">
          <div :class="infoRowClass">
            <div class="truncate text-base font-semibold" :title="module.nickname">{{ module.nickname }}</div>
            <pv-status-light v-if="module.cameraQuirks.quirks.CompletelyBroken" color="error"
              >Unsupported</pv-status-light
            >
            <pv-status-light v-else color="#c5c5c5">Deactivated</pv-status-light>
          </div>
          <div class="truncate text-(--pv-on-surface-muted)">{{ module.cameraQuirks.baseName }}</div>
          <div class="truncate">
            {{ pluralize(module.pipelineNicknames.length, "pipeline") }} ·
            {{ pluralize(module.calibrations.length, "calibration") }}
          </div>
        </div>
        <div class="mt-auto flex items-center gap-2">
          <pv-button
            size="sm"
            :icon="IconInformationOutline"
            class="flex-1"
            @click="
              setCameraView(
                module.matchedCameraInfo,
                cameraConnected(module.matchedCameraInfo.uniquePath),
                summarizeDisabled(module)
              )
            "
          >
            Details
          </pv-button>
          <pv-button
            variant="primary"
            size="sm"
            :icon="IconPlus"
            class="flex-1"
            :loading="activatingModule"
            :disabled="module.cameraQuirks.quirks.CompletelyBroken"
            @click="activateModule(module)"
          >
            Activate
          </pv-button>
          <pv-button
            variant="danger"
            size="icon"
            :icon="IconTrashCanOutline"
            aria-label="Delete"
            :loading="module.uniqueName === deletingCamera"
            @click="
              () =>
                (confirmDeleteDialog = {
                  show: true,
                  nickname: module.nickname,
                  cameraUniqueName: module.uniqueName
                })
            "
          />
        </div>
      </pv-card>

      <!-- Unassigned cameras -->
      <pv-card v-for="(camera, index) in unmatchedCameras" :key="index" :class="cardClass">
        <div :class="previewClass">
          <IconCancel v-if="cameraCompletelyBroken(camera)" class="size-10 text-[#c5c5c5]" aria-hidden="true" />
          <IconUsb v-else class="size-10 text-[#c5c5c5]" aria-hidden="true" />
        </div>
        <div class="text-sm">
          <div :class="infoRowClass">
            <div class="truncate text-base font-semibold" :title="camera.name">{{ camera.name }}</div>
            <pv-status-light v-if="cameraCompletelyBroken(camera)" color="error">Unsupported</pv-status-light>
            <pv-status-light v-else color="onSurface" hollow>Unassigned</pv-status-light>
          </div>
          <div class="truncate text-(--pv-on-surface-muted)">
            <span v-if="camera.type === PVUsbCamera">USB Camera</span>
            <span v-else-if="camera.type === PVCSICamera">CSI Camera</span>
            <span v-else-if="camera.type === PVFileCamera">File Camera</span>
            <span v-else>Unknown Camera</span>
          </div>
          <div class="flex gap-1.5">
            <span class="text-(--pv-on-surface-muted)">Path</span>
            <span class="truncate" :title="camera.path">{{ camera.path }}</span>
          </div>
        </div>
        <div class="mt-auto flex items-center gap-2">
          <pv-button size="sm" :icon="IconInformationOutline" class="flex-1" @click="setCameraView(camera, false)">
            Details
          </pv-button>
          <pv-button
            variant="primary"
            size="sm"
            :icon="IconPlus"
            class="flex-1"
            :loading="assigningCamera"
            :disabled="cameraCompletelyBroken(camera)"
            @click="assignCamera(camera)"
          >
            Activate
          </pv-button>
        </div>
      </pv-card>

      <!-- Additional cameras info -->
      <div class="text-pv-on-background flex flex-col items-center justify-center gap-2 px-4 py-12 text-center">
        <IconPlus class="size-10" aria-hidden="true" />
        Additional plugged in cameras will display here
      </div>
    </div>

    <!-- Camera details modal -->
    <pv-dialog v-model="viewingDetails" :max-width="800">
      <pv-card v-if="viewingCamera[0] !== null" class="flex flex-col gap-3">
        <div class="flex items-center justify-between gap-2 text-lg font-semibold">
          <span class="flex-1 wrap-break-word">
            {{ viewingCamera[0].name }}
          </span>
          <pv-button
            size="sm"
            :icon="IconOpenInNew"
            :disabled="!viewingConfig?.streamPorts"
            @click="openStream(viewingConfig?.streamPorts?.input)"
          >
            Raw
          </pv-button>
          <pv-button
            size="sm"
            :icon="IconOpenInNew"
            :disabled="!viewingConfig?.streamPorts"
            @click="openStream(viewingConfig?.streamPorts?.output)"
          >
            Processed
          </pv-button>
          <pv-button variant="text" size="icon" :icon="IconClose" @click="setCameraView(null, null)" />
        </div>
        <div v-if="!viewingCamera[1]">
          <PvCameraInfoCard :camera="viewingCamera[0]" />
        </div>
        <div v-else-if="viewingConfig?.mismatch">
          <pv-alert
            class="mb-3"
            color="buttonActive"
            text="A different camera may have been connected to this device! Compare the following information carefully."
            :icon="IconInformationOutline"
          />
          <PvCameraMatchCard :saved="viewingCamera[0]" :current="getMatchedDevice(viewingCamera[0])" />
        </div>
        <div v-else>
          <PvCameraInfoCard :camera="getMatchedDevice(viewingCamera[0])" />
        </div>
        <pv-table v-if="viewingConfig">
          <tbody>
            <tr v-if="viewingConfig.streamPorts && useStateStore().backendResults[viewingConfig.uniqueName]">
              <td>Frames Processed:</td>
              <td class="tabular-nums">
                {{ useStateStore().backendResults[viewingConfig.uniqueName].sequenceID }} ({{
                  Math.round(useStateStore().backendResults[viewingConfig.uniqueName].fps)
                }}
                FPS)
              </td>
            </tr>
            <tr>
              <td>Pipelines:</td>
              <td>{{ pipelineList(viewingConfig) }}</td>
            </tr>
            <tr>
              <td>Calibrations:</td>
              <td>{{ calibrationList(viewingConfig) }}</td>
            </tr>
          </tbody>
        </pv-table>
      </pv-card>
    </pv-dialog>

    <pv-delete-modal
      v-model="confirmDeleteDialog.show"
      title="Delete Camera"
      :description="`Are you sure you want to delete the camera '${confirmDeleteDialog.nickname}'? This action cannot be undone.`"
      :expected-confirmation-text="confirmDeleteDialog.nickname"
      :on-confirm="() => deleteThisCamera(confirmDeleteDialog.cameraUniqueName)"
    />
  </div>
</template>
