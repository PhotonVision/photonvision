<script setup lang="ts">
import { inject, computed, ref, watch, useTemplateRef } from "vue";
import { useStateStore } from "@/stores/StateStore";
import { useSettingsStore } from "@/stores/settings/GeneralSettingsStore";
import MetricsChart from "./MetricsChart.vue";
import { axiosPost, forceReloadPage } from "@/lib/PhotonUtils";
import IconEye from "~icons/mdi/eye";
import IconDownload from "~icons/mdi/download";
import IconImport from "~icons/mdi/import";
import IconExport from "~icons/mdi/export";
import IconRestart from "~icons/mdi/restart";
import IconUpload from "~icons/mdi/upload";
import IconRestartAlert from "~icons/mdi/restart-alert";
import IconTrashCanOutline from "~icons/mdi/trash-can-outline";
import IconInformation from "~icons/mdi/information";

import { metricsHistorySnapshot } from "@/stores/settings/GeneralSettingsStore";

const restartProgram = async () => {
  if (await axiosPost("utils/restartProgram", "restart PhotonVision")) {
    await forceReloadPage();
  }
};
const restartDevice = async () => {
  if (await axiosPost("utils/restartDevice", "restart the device")) {
    await forceReloadPage();
  }
};

const address = inject<string>("backendHost");

const offlineUpdate = useTemplateRef("offlineUpdate");
const openOfflineUpdatePrompt = () => {
  offlineUpdate.value?.click();
};

const offlineUpdateRegex = new RegExp("photonvision-((?:dev-)?v[\\w.-]+)-((?:linux|win|mac)[\\w-]+)\\.jar");
const majorVersionRegex = new RegExp("(?:dev-)?(\\d+)\\.\\d+\\.\\d+");

const offlineUpdateDialog = ref({ show: false, confirmString: "" });
const pendingOfflineUpdate = ref<File | null>(null);

const handleOfflineUpdateRequest = async () => {
  const files = offlineUpdate.value?.files;
  if (!files?.length) return;
  pendingOfflineUpdate.value = files[0];

  const match = files[0].name.match(offlineUpdateRegex);
  if (!match) {
    useStateStore().showSnackbarMessage({
      message: "Selected file does not match expected naming convention.",
      color: "error"
    });
    return;
  }

  const version = match[1] as string;
  const arch = match[2] as string;

  const currentVersion = useSettingsStore().general.imageVersion;
  const currentArch = useSettingsStore().general.wpilibArch;

  const versionMajor = version.match(majorVersionRegex)?.[1];
  const currentVersionMajor = currentVersion?.match(majorVersionRegex)?.[1];

  const versionMatch = currentVersion ? versionMajor === currentVersionMajor : false;
  const dev = version.includes("dev");

  if (currentArch && arch !== currentArch) {
    useStateStore().showSnackbarMessage({
      message: `Selected file architecture (${arch}) does not match device architecture (${currentArch}).`,
      color: "error"
    });
    return;
  } else if (versionMatch && !dev) {
    await handleOfflineUpdate(files[0]);
  } else if (!versionMatch && !dev) {
    offlineUpdateDialog.value = {
      show: true,
      confirmString: `You are attempting to update from PhotonVision ${currentVersion} on image ${useSettingsStore().general.imageVersion} to ${version} from a different FRC year. These versions may be incompatible. Are you sure you want to proceed?`
    };
  } else if (versionMatch && dev) {
    offlineUpdateDialog.value = {
      show: true,
      confirmString:
        "You are attempting to update to a dev version. This could result in instability. Are you sure you want to proceed?"
    };
  } else if (!versionMatch && dev) {
    offlineUpdateDialog.value = {
      show: true,
      confirmString: `You are attempting to update to a dev version, from PhotonVision ${currentVersion} on image ${useSettingsStore().general.imageVersion} to ${version} from a different FRC year. These versions may be incompatible, and you may experience instability. Are you sure you want to proceed?`
    };
  }
};

const handleOfflineUpdate = async (file: File) => {
  const formData = new FormData();
  formData.append("jarData", file);
  useStateStore().showSnackbarMessage({
    message: "New Software Upload in Progress...",
    color: "secondary",
    timeout: -1
  });
  if (
    await axiosPost("utils/offlineUpdate", "upload new software", formData, {
      headers: { "Content-Type": "multipart/form-data" },
      onUploadProgress: ({ progress }: { progress?: number }) => {
        const uploadPercentage = (progress || 0) * 100.0;
        if (uploadPercentage < 99.5) {
          useStateStore().showSnackbarMessage({
            message: "New Software Upload in Progress",
            color: "secondary",
            timeout: -1,
            progressBar: uploadPercentage,
            progressBarColor: "primary"
          });
        }
      }
    })
  ) {
    useStateStore().showSnackbarMessage({
      message: "Installing uploaded software...",
      color: "secondary",
      timeout: -1
    });
    await forceReloadPage();
  }
};

const exportLogFile = useTemplateRef("exportLogFile");
const openExportLogsPrompt = () => {
  exportLogFile.value?.click();
};

const exportSettings = useTemplateRef("exportSettings");
const openExportSettingsPrompt = () => {
  exportSettings.value?.click();
};

enum ImportType {
  AllSettings,
  HardwareConfig,
  HardwareSettings,
  NetworkConfig,
  FieldLayout
}

const showImportDialog = ref(false);
const importType = ref<ImportType>(ImportType.AllSettings);
const importFile = ref<File | null>(null);

const handleSettingsImport = async () => {
  if (importType.value === undefined || importFile.value === null) return;
  const formData = new FormData();
  formData.append("data", importFile.value);
  let settingsEndpoint: string;
  switch (importType.value) {
    case ImportType.HardwareConfig:
      settingsEndpoint = "/hardwareConfig";
      break;
    case ImportType.HardwareSettings:
      settingsEndpoint = "/hardwareSettings";
      break;
    case ImportType.NetworkConfig:
      settingsEndpoint = "/networkConfig";
      break;
    case ImportType.FieldLayout:
      settingsEndpoint = "/fieldLayout";
      break;
    default:
    case ImportType.AllSettings:
      settingsEndpoint = "";
      break;
  }
  await axiosPost(`settings${settingsEndpoint}`, "import settings", formData, {
    headers: { "Content-Type": "multipart/form-data" }
  });
  showImportDialog.value = false;
  importType.value = ImportType.AllSettings;
  importFile.value = null;
};

const showFactoryReset = ref(false);
const nukePhotonConfigDirectory = async () => {
  if (await axiosPost("utils/nukeConfigDirectory", "delete the config directory")) {
    await forceReloadPage();
  }
};

interface MetricItem {
  header: string;
  value?: string;
}

const generalMetrics = computed<MetricItem[]>(() => {
  const stats = [
    { header: "Version", value: useSettingsStore().general.version || "Unknown" },
    { header: "Image Version", value: useSettingsStore().general.imageVersion || "Unknown" },
    { header: "Hardware Model", value: useSettingsStore().general.hardwareModel || "Unknown" },
    { header: "Platform", value: useSettingsStore().general.hardwarePlatform || "Unknown" },
    { header: "GPU Acceleration", value: useSettingsStore().general.gpuAcceleration || "None detected" }
  ];

  if (!useSettingsStore().network.networkingDisabled) {
    stats.push({ header: "IP Address", value: useSettingsStore().metrics.ipAddress || "Unknown" });
  }

  return stats;
});

// @ts-expect-error This uses Intl.DurationFormat which is newly implemented and not available in TS.
const durationFormatter = new Intl.DurationFormat("en", { style: "narrow" });
const platformMetrics = computed<MetricItem[]>(() => {
  const metrics = useSettingsStore().metrics;
  const stats = [
    {
      header: "Uptime",
      value: (() => {
        const seconds = metrics.uptime;
        if (seconds === undefined) return "Unknown";

        const days = Math.floor(seconds / 86400);
        const hours = Math.floor((seconds % 86400) / 3600);
        const minutes = Math.floor((seconds % 3600) / 60);
        const secs = Math.floor(seconds % 60);

        return durationFormatter.format({
          days: days,
          hours: hours,
          minutes: minutes,
          seconds: secs
        });
      })()
    }
  ];

  stats.push({
    header: "Disk Usage",
    value: metrics.diskUtilPct === undefined ? "Unknown" : `${metrics.diskUtilPct.toFixed(1)}%`
  });

  if (metrics.npuUsage && metrics.npuUsage.length > 0) {
    stats.push({
      header: "NPU Usage",
      value: metrics.npuUsage?.map((usage, index) => `Core${index} ${usage}%`).join(", ") || "Unknown"
    });
  }

  if (metrics.gpuMem && metrics.gpuMemUtil && metrics.gpuMem > 0 && metrics.gpuMemUtil > 0) {
    stats.push({
      header: "GPU Memory Usage",
      value: `${metrics.gpuMemUtil}MB of ${metrics.gpuMem}MB`
    });
  }

  if (metrics.cpuThr) {
    stats.push({
      header: "CPU Throttling",
      value: metrics.cpuThr.toString()
    });
  }

  if (metrics.recvBitRate && metrics.recvBitRate !== -1) {
    stats.push({
      header: "Received Bit Rate",
      value: `${(metrics.recvBitRate / 1e6).toFixed(5)} Mb/s`
    });
  }

  return stats;
});

const cpuUsageData = ref<{ time: number; value: number }[]>([]);
const cpuMemoryUsageData = ref<{ time: number; value: number }[]>([]);
const cpuTempData = ref<{ time: number; value: number }[]>([]);
const networkUsageData = ref<{ time: number; value: number }[]>([]);

watch(metricsHistorySnapshot, () => {
  cpuUsageData.value = metricsHistorySnapshot.value.map((entry) => ({
    time: entry.time,
    value: entry.metrics.cpuUtil ?? 0
  }));
  cpuMemoryUsageData.value = metricsHistorySnapshot.value.map((entry) => ({
    time: entry.time,
    value: entry.metrics.ramUtil === -1 ? -1 : ((entry.metrics.ramUtil ?? 0) / (entry.metrics.ramMem ?? -1.0)) * 100
  }));
  cpuTempData.value = metricsHistorySnapshot.value.map((entry) => ({
    time: entry.time,
    value: entry.metrics.cpuTemp ?? 0
  }));
  networkUsageData.value = metricsHistorySnapshot.value.map((entry) => ({
    time: entry.time,
    value: entry.metrics.sentBitRate === -1 ? -1 : (entry.metrics.sentBitRate ?? 0) / 1e6
  }));
});
</script>

<template>
  <div class="mb-3 flex flex-wrap gap-3">
    <!-- Device control card -->
    <div class="flex-1">
      <pv-card class="flex h-full flex-col justify-between">
        <div class="flex justify-between pb-2 text-lg font-semibold">
          <span>Device Control</span>
        </div>
        <div class="flex-0-0 pb-4">
          <pv-table>
            <tbody>
              <tr v-for="(item, itemIndex) in generalMetrics.concat(platformMetrics)" :key="itemIndex">
                <td :key="itemIndex" class="text-gray-200">
                  {{ item.header }}
                </td>
                <td :key="itemIndex">
                  {{ item.value }}
                </td>
              </tr>
            </tbody>
          </pv-table>
        </div>
        <div class="flex-0-0 pt-0 pb-4">
          <div class="flex flex-wrap">
            <div class="flex-1 pr-3">
              <pv-button variant="passive" :icon="IconEye" block @click="useStateStore().showLogModal = true">
                <span class="open-label">View Logs</span>
              </pv-button>
            </div>
            <div class="flex-1 pl-3">
              <pv-button variant="passive" :icon="IconDownload" block @click="openExportLogsPrompt">
                <span class="open-label">Download Logs</span>

                <!-- Special hidden link that gets 'clicked' when the user exports journalctl logs -->
                <a
                  ref="exportLogFile"
                  style="color: black; text-decoration: none; display: none"
                  :href="`http://${address}/api/utils/photonvision-journalctl.txt`"
                  download="photonvision-journalctl.txt"
                  target="_blank"
                />
              </pv-button>
            </div>
          </div>
        </div>
        <div class="flex-0-0 pt-0 pb-4">
          <div class="flex flex-wrap">
            <div class="flex-1 pr-3">
              <pv-button variant="passive" :icon="IconImport" block @click="() => (showImportDialog = true)">
                <span class="open-label">Import Settings</span>
              </pv-button>
            </div>
            <div class="flex-1 pl-3">
              <pv-button variant="passive" :icon="IconExport" block @click="openExportSettingsPrompt">
                <span class="open-label">Export Settings</span>
              </pv-button>
            </div>
          </div>
        </div>
        <div class="flex-0-0 pt-0 pb-4">
          <div class="flex flex-wrap">
            <div class="w-full pr-3 sm:w-1/2">
              <pv-button variant="primary" :icon="IconRestart" block @click="restartProgram">
                <span class="open-label">Restart Software</span>
              </pv-button>
            </div>
            <div class="w-full pl-3 sm:w-1/2">
              <pv-button variant="passive" :icon="IconUpload" block @click="openOfflineUpdatePrompt">
                <span class="open-label">Offline Update</span>
              </pv-button>
              <input
                ref="offlineUpdate"
                type="file"
                accept=".jar"
                style="display: none"
                @change="handleOfflineUpdateRequest"
              />
            </div>
          </div>
        </div>
        <div class="flex-0-0 pt-0">
          <div class="flex flex-wrap">
            <div class="w-full pr-3 sm:w-1/2">
              <pv-button variant="primary" :icon="IconRestartAlert" block @click="restartDevice">
                <span class="open-label">Reboot Device</span>
              </pv-button>
            </div>
            <div class="w-full pl-3 sm:w-1/2">
              <pv-button variant="danger" :icon="IconTrashCanOutline" block @click="() => (showFactoryReset = true)">
                <span class="open-icon"> Factory Reset </span>
              </pv-button>
            </div>
          </div>
        </div>
      </pv-card>
    </div>

    <!-- Device metrics card -->
    <div class="flex-1">
      <pv-card class="flex h-full flex-col">
        <div class="flex justify-between pb-2 text-lg font-semibold">
          <span>Device Metrics</span>
        </div>
        <div class="flex grow flex-col">
          <div class="flex justify-between pb-2">
            <span>CPU Usage</span>
            <span class="font-semibold">{{ Math.round(cpuUsageData.at(-1)?.value ?? 0) }}%</span>
          </div>
          <Suspense>
            <!-- Allows us to import echarts when it's actually needed  -->
            <MetricsChart id="chart" :data="cpuUsageData" type="percentage" :min="0" :max="100" color="blue" />
            <template #fallback> Loading... </template>
          </Suspense>
        </div>
        <div class="flex grow flex-col">
          <div class="flex justify-between pt-4 pb-2">
            <span>CPU Memory Usage</span>
            <span class="font-semibold">{{ Math.round(cpuMemoryUsageData.at(-1)?.value ?? 0) }}%</span>
          </div>
          <Suspense>
            <!-- Allows us to import echarts when it's actually needed  -->
            <MetricsChart id="chart" :data="cpuMemoryUsageData" type="percentage" :min="0" :max="100" color="purple" />
            <template #fallback> Loading... </template>
          </Suspense>
        </div>
        <div class="flex grow flex-col">
          <div class="flex justify-between pt-4 pb-2">
            <span>CPU Temperature</span>
            <span class="font-semibold"
              >{{ cpuTempData.at(-1)?.value === -1 ? "--- " : Math.round(cpuTempData.at(-1)?.value ?? 0) }}°C</span
            >
          </div>
          <Suspense>
            <!-- Allows us to import echarts when it's actually needed  -->
            <MetricsChart id="chart" :data="cpuTempData" type="temperature" :min="0" :max="100" color="red" />
            <template #fallback> Loading... </template>
          </Suspense>
        </div>
        <div class="flex grow flex-col">
          <div class="flex justify-between pt-4 pb-2">
            <pv-tooltipped-label
              label="Network Usage"
              :icon="IconInformation"
              location="top"
              tooltip="Measured rate for this coprocessor ONLY. This FMS limit is for ALL robot communication. If you are experiencing bandwidth issues while under this limit, check other sources."
              class="text-base!"
            />
            <span class="font-semibold"
              >{{
                networkUsageData.at(-1)?.value === -1 ? "---" : networkUsageData.at(-1)?.value.toFixed(3)
              }}
              Mb/s</span
            >
          </div>
          <Suspense>
            <!-- Allows us to import echarts when it's actually needed  -->
            <MetricsChart id="chart" :data="networkUsageData" type="mb" :min="0" :max="10" color="green" />
            <template #fallback> Loading... </template>
          </Suspense>
        </div>
      </pv-card>
    </div>
  </div>

  <!-- Factory reset modal -->
  <pv-delete-modal
    v-model="showFactoryReset"
    title="Factory Reset PhotonVision"
    description="This will delete all settings and configurations stored on this device, including network settings. This action cannot be undone."
    expected-confirmation-text="Delete Everything"
    :on-confirm="nukePhotonConfigDirectory"
    :on-backup="openExportSettingsPrompt"
    delete-text="Factory reset"
  />

  <!-- Import settings modal -->
  <pv-dialog
    v-model="showImportDialog"
    :width="600"
    @update:modelValue="
      () => {
        importType = ImportType.AllSettings;
        importFile = null;
      }
    "
  >
    <pv-card>
      <div class="pb-0 text-lg font-semibold">Import Settings</div>
      <div>
        Upload and apply previously saved or exported PhotonVision settings to this device
        <div class="pt-4">
          <pv-select
            v-model="importType"
            label="Type"
            tooltip="Select the type of settings file you are trying to upload"
            :items="[
              { value: ImportType.AllSettings, name: 'All Settings' },
              { value: ImportType.HardwareConfig, name: 'Hardware Config' },
              { value: ImportType.HardwareSettings, name: 'Hardware Settings' },
              { value: ImportType.NetworkConfig, name: 'Network Config' },
              { value: ImportType.FieldLayout, name: 'Field Layout' }
            ]"
            :select-cols="10"
            style="width: 100%"
          />
          <pv-file-input
            v-model="importFile"
            class="pb-5"
            label="File"
            :disabled="importType === undefined"
            :error-message="importType === undefined ? 'Settings type not selected' : ''"
            :accept="importType === ImportType.AllSettings ? '.zip' : '.json'"
          />
          <pv-button
            variant="primary"
            :icon="IconImport"
            block
            :disabled="importFile === null"
            @click="handleSettingsImport"
          >
            <span class="open-label">Import Settings</span>
          </pv-button>
        </div>
      </div>
    </pv-card>
  </pv-dialog>

  <pv-dialog v-model="offlineUpdateDialog.show" :width="700">
    <pv-card>
      <div class="text-center text-lg font-semibold">Offline Update</div>
      <div class="pt-0 pb-3">
        <span> {{ offlineUpdateDialog.confirmString }} </span>
      </div>
      <div class="pt-3">
        <div class="text-pv-on-surface flex flex-wrap items-center">
          <div class="w-full">
            <pv-button
              variant="primary"
              :icon="IconUpload"
              block
              @click="
                offlineUpdateDialog.show = false;
                if (pendingOfflineUpdate) {
                  handleOfflineUpdate(pendingOfflineUpdate);
                  pendingOfflineUpdate = null;
                }
              "
            >
              <span class="open-label"> Confirm Update </span>
            </pv-button>
          </div>
        </div>
      </div>
    </pv-card>
  </pv-dialog>

  <a
    ref="exportSettings"
    style="color: black; text-decoration: none; display: none"
    :href="`http://${address}/api/settings/photonvision_config.zip`"
    download="photonvision-settings.zip"
    target="_blank"
  />
</template>

<style scoped>
@media only screen and (max-width: 351px) {
  .open-icon {
    margin: 0 !important;
  }
  .open-label {
    display: none;
  }
}
</style>
