<script setup lang="ts">
import { ref, computed, inject, useTemplateRef } from "vue";
import { useStateStore } from "@/stores/StateStore";
import { useSettingsStore } from "@/stores/settings/GeneralSettingsStore";
import { type ObjectDetectionModelProperties } from "@/types/SettingTypes";
import IconImport from "~icons/mdi/import";
import IconExport from "~icons/mdi/export";
import IconTrash from "~icons/mdi/trash";
import IconTrashCanOutline from "~icons/mdi/trash-can-outline";
import IconPencil from "~icons/mdi/pencil";
import IconInformation from "~icons/mdi/information";

import { axiosPost } from "@/lib/PhotonUtils";

const showImportDialog = ref(false);
const showInfo = ref({ show: false, model: {} as ObjectDetectionModelProperties });
const confirmDeleteDialog = ref({ show: false, model: {} as ObjectDetectionModelProperties });
const showRenameDialog = ref({
  show: false,
  model: {} as ObjectDetectionModelProperties,
  newName: ""
});

const address = inject<string>("backendHost");

const importModelFile = ref<File | null>(null);
const importModelBinFile = ref<File | null>(null);
const importLabels = ref<string | null>(null);
const importHeight = ref<number | null>(null);
const importWidth = ref<number | null>(null);
const importVersion = ref<string | number>("");

const supportedBackends = computed(() => useSettingsStore().general.supportedBackends || []);
const supportsNcnn = computed(() => supportedBackends.value.includes("NCNN"));
const supportsRknn = computed(() => supportedBackends.value.includes("RKNN"));
const supportsRubik = computed(() => supportedBackends.value.includes("RUBIK"));

const acceptedModelExtensions = computed(() => {
  const extensions: string[] = [];
  if (supportsRknn.value) extensions.push(".rknn");
  if (supportsRubik.value) extensions.push(".tflite");
  if (supportsNcnn.value) extensions.push(".ncnn.param");
  return extensions.join(",");
});

const importVersionItems = computed(() => {
  if (supportsRknn.value) {
    return ["YOLOv5", "YOLOv8", "YOLO11"];
  }
  return ["YOLOv8", "YOLO11"];
});

const importHelpText = computed(() => {
  const parts: string[] = [];
  if (supportsRknn.value) {
    parts.push("RKNN: upload a `.rknn` YOLOv5/v8/v11 model.");
  }
  if (supportsRubik.value) {
    parts.push("Rubik: upload a `.tflite` YOLOv8/v11 model.");
  }
  if (supportsNcnn.value) {
    parts.push(
      "NCNN: upload matching `.ncnn.param` and `.ncnn.bin` files that share the same basename (e.g. myModel.ncnn.param and myModel.ncnn.bin)."
    );
  }
  if (parts.length === 0) {
    return "If you're seeing this, something broke; please file a ticket and tell us the details of your situation.";
  }
  return "Upload a new object detection model to this device that can be used in a pipeline. " + parts.join(" ");
});

// TODO gray out the button when model is uploading
const handleImport = async () => {
  if (importModelFile.value === null) return;
  if (supportsNcnn.value && importModelFile.value.name.endsWith(".ncnn.param") && importModelBinFile.value === null) {
    return;
  }

  const formData = new FormData();

  formData.append("modelFile", importModelFile.value);
  if (importModelBinFile.value !== null) {
    formData.append("modelBinFile", importModelBinFile.value);
  }
  formData.append("labels", importLabels.value?.toString() || "");
  formData.append("height", importHeight.value?.toString() || "");
  formData.append("width", importWidth.value?.toString() || "");
  formData.append("version", importVersion.value?.toString() || "");

  useStateStore().showSnackbarMessage({
    message: "Importing Object Detection Model...",
    color: "secondary",
    timeout: -1
  });

  if (
    await axiosPost("objectdetection/import", "import an object detection model", formData, {
      headers: { "Content-Type": "multipart/form-data" },
      onUploadProgress: ({ progress }: { progress?: number }) => {
        const uploadPercentage = (progress || 0) * 100.0;
        if (uploadPercentage < 99.5) {
          useStateStore().showSnackbarMessage({
            message: "Object Detection Model Upload in Process, " + uploadPercentage.toFixed(2) + "% complete",
            color: "secondary",
            timeout: -1
          });
        }
      }
    })
  ) {
    useStateStore().showSnackbarMessage({
      message: "Processing uploaded Object Detection Model...",
      color: "secondary",
      timeout: -1
    });
  }

  showImportDialog.value = false;

  importModelFile.value = null;
  importModelBinFile.value = null;
  importLabels.value = null;
  importHeight.value = null;
  importWidth.value = null;
  importVersion.value = "";
};

const deleteModel = async (model: ObjectDetectionModelProperties) => {
  await axiosPost("objectdetection/delete", "delete an object detection model", {
    modelPath: model.modelPath
  });
};

const renameModel = async (model: ObjectDetectionModelProperties, newName: string) => {
  useStateStore().showSnackbarMessage({
    message: "Renaming Object Detection Model...",
    color: "secondary",
    timeout: -1
  });

  await axiosPost("objectdetection/rename", "rename an object detection model", {
    modelPath: model.modelPath,
    newName: newName
  });
  showRenameDialog.value.show = false;
};

// Filters out models that are not supported by the current backend, and returns a flattened list.
const supportedModels = computed(() => {
  const { availableModels, supportedBackends } = useSettingsStore().general;
  const isSupported = (model: ObjectDetectionModelProperties) => {
    // Check if model's family is in the list of supported backends
    return supportedBackends.some((backend: string) => backend.toLowerCase() === model.family.toLowerCase());
  };

  // Filter models where the family is supported and flatten the list
  return availableModels.filter(isSupported);
});

const exportModels = useTemplateRef("exportModels");
const openExportPrompt = () => {
  exportModels.value?.click();
};

const exportIndividualModel = useTemplateRef("exportIndividualModel");
const openExportIndividualModelPrompt = () => {
  exportIndividualModel.value?.click();
};

const showNukeDialog = ref(false);
const nukeModels = async () => {
  await axiosPost("objectdetection/nuke", "clear and reset object detection models");
};

const showBulkImportDialog = ref(false);
const importFile = ref<File | null>(null);
const handleBulkImport = async () => {
  if (importFile.value === null) return;

  const formData = new FormData();
  formData.append("data", importFile.value);

  if (
    await axiosPost("objectdetection/bulkimport", "import object detection models", formData, {
      headers: { "Content-Type": "multipart/form-data" },
      onUploadProgress: ({ progress }: { progress?: number }) => {
        const uploadPercentage = (progress || 0) * 100.0;
        if (uploadPercentage < 99.5) {
          useStateStore().showSnackbarMessage({
            message: "Object Detection Models Upload in Progress",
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
      message: "Importing New Object Detection Models...",
      color: "secondary",
      timeout: -1
    });
  }
  showBulkImportDialog.value = false;
  importFile.value = null;
};
</script>

<template>
  <pv-card class="mb-3">
    <div class="pb-3 text-lg font-semibold">Object Detection</div>
    <div class="pt-0">
      <div class="flex items-center justify-between gap-3 pb-4 max-sm:flex-col max-sm:items-stretch">
        <div class="flex flex-wrap gap-3 max-sm:grid max-sm:grid-cols-1">
          <pv-button
            variant="primary"
            :icon="IconImport"
            class="justify-center"
            @click="() => (showImportDialog = true)"
          >
            <span class="max-[351px]:hidden">Import Model</span>
          </pv-button>
          <pv-dialog
            v-model="showImportDialog"
            :width="600"
            @update:modelValue="
              () => {
                importModelFile = null;
                importModelBinFile = null;
                importLabels = null;
                importHeight = null;
                importWidth = null;
                importVersion = '';
              }
            "
          >
            <pv-card>
              <div class="pb-2 text-lg font-semibold">Import New Object Detection Model</div>
              <div>
                <span>{{ importHelpText }}</span>
                <div class="pt-4">
                  <pv-file-input
                    v-model="importModelFile"
                    variant="underlined"
                    :label="supportsNcnn ? `Model File ('.ncnn.param')` : 'Model File'"
                    :accept="acceptedModelExtensions"
                  />
                  <pv-file-input
                    v-if="supportsNcnn"
                    v-model="importModelBinFile"
                    variant="underlined"
                    label="Model Bin File (.ncnn.bin)"
                    accept=".ncnn.bin"
                    tooltip="Required when uploading an NCNN .ncnn.param model"
                  />
                  <pv-text-field
                    v-model="importLabels"
                    label="Labels"
                    placeholder="Comma separated labels, no spaces"
                    type="text"
                    variant="underlined"
                  />
                  <pv-text-field v-model="importWidth" variant="underlined" label="Width" type="number" />
                  <pv-text-field v-model="importHeight" variant="underlined" label="Height" type="number" />
                  <pv-select
                    v-model="importVersion"
                    label="Model Version"
                    data-testid="import-version-select"
                    :items="importVersionItems"
                  />
                  <pv-button
                    variant="primary"
                    :icon="IconImport"
                    block
                    :disabled="
                      importModelFile === null ||
                      (supportsNcnn && importModelFile?.name?.endsWith('.ncnn.param') && importModelBinFile === null) ||
                      importLabels === null ||
                      importWidth === null ||
                      importHeight === null ||
                      importVersion === ''
                    "
                    @click="handleImport()"
                  >
                    <span class="max-[351px]:hidden">Import Object Detection Model</span>
                  </pv-button>
                </div>
              </div>
            </pv-card>
          </pv-dialog>
          <pv-button
            variant="passive"
            :icon="IconImport"
            class="justify-center"
            @click="() => (showBulkImportDialog = true)"
          >
            <span class="max-[351px]:hidden">Bulk Import</span>
          </pv-button>
          <pv-dialog v-model="showBulkImportDialog" width="600">
            <pv-card>
              <div class="pb-2 text-lg font-semibold">Import Multiple Object Detection Models</div>
              <div>
                Upload a zip file containing multiple object detection models to this device. Note this zip file should
                only come from a previous export of object detection models.
                <div class="pt-4">
                  <pv-file-input v-model="importFile" label="Zip File" accept=".zip" />
                  <pv-button
                    variant="primary"
                    :icon="IconImport"
                    block
                    :disabled="importFile === null"
                    @click="handleBulkImport()"
                  >
                    <span class="max-[351px]:hidden">Bulk Import</span>
                  </pv-button>
                </div>
              </div>
            </pv-card>
          </pv-dialog>
          <pv-button variant="passive" :icon="IconExport" @click="openExportPrompt">
            <span class="max-[351px]:hidden">Export Models</span>
          </pv-button>
          <a
            ref="exportModels"
            style="color: black; text-decoration: none; display: none"
            :href="`http://${address}/api/objectdetection/export`"
            download="photonvision-object-detection-models-export.zip"
            target="_blank"
          />
        </div>
        <div class="flex-none max-sm:grid max-sm:grid-cols-1">
          <pv-button variant="danger" :icon="IconTrash" @click="() => (showNukeDialog = true)">
            <span class="max-[351px]:hidden">Reset Models</span>
          </pv-button>
        </div>
      </div>
      <div class="flex flex-wrap">
        <div class="flex-1">
          <pv-table
            fixed-header
            height="100%"
            dark
            striped="odd"
            class="h-full w-full text-left [&_table]:table-fixed [&_td]:!text-left [&_td]:!text-base [&_th]:!text-left [&_th]:!text-base"
          >
            <colgroup>
              <col class="w-[clamp(9rem,22%,16rem)] max-sm:w-32" />
              <col />
              <col class="w-46 max-sm:w-17" />
            </colgroup>
            <thead>
              <tr>
                <th>Model</th>
                <th>Labels</th>
                <th class="!text-center">Actions</th>
              </tr>
            </thead>
            <tbody data-testid="model-table">
              <tr v-for="model in supportedModels" :key="model.modelPath">
                <td class="font-semibold [overflow-wrap:anywhere]">{{ model.nickname }}</td>
                <td>
                  <div
                    class="line-clamp-3 overflow-hidden leading-[1.4] [overflow-wrap:anywhere] text-[var(--pv-on-surface-muted)]"
                    :title="model.labels.join(', ')"
                  >
                    {{ model.labels.join(", ") }}
                  </div>
                </td>
                <td>
                  <div class="flex justify-center gap-2 max-sm:flex-col max-sm:items-center">
                    <pv-button
                      size="icon"
                      variant="danger"
                      title="Delete Model"
                      @click="() => (confirmDeleteDialog = { show: true, model })"
                    >
                      <IconTrashCanOutline class="size-5" aria-hidden="true" />
                    </pv-button>
                    <pv-button
                      size="icon"
                      variant="primary"
                      title="Rename Model"
                      @click="() => (showRenameDialog = { show: true, model, newName: '' })"
                    >
                      <IconPencil class="size-5" aria-hidden="true" />
                    </pv-button>
                    <pv-button
                      size="icon"
                      variant="passive"
                      title="Model Info"
                      @click="() => (showInfo = { show: true, model })"
                    >
                      <IconInformation class="size-5" aria-hidden="true" />
                    </pv-button>
                  </div>
                </td>
              </tr>
              <tr v-if="supportedModels.length === 0">
                <td colspan="3" class="!p-8 !text-center text-[var(--pv-on-surface-muted)]">
                  No compatible object detection models found.
                </td>
              </tr>
            </tbody>
          </pv-table>

          <pv-delete-modal
            v-model="confirmDeleteDialog.show"
            :width="500"
            :on-confirm="() => deleteModel(confirmDeleteDialog.model)"
            title="Delete Object Detection Model"
            :description="`Are you sure you want to delete the model ${confirmDeleteDialog.model.nickname}?`"
            delete-text="Delete model"
          />

          <pv-dialog v-model="showRenameDialog.show" :width="600">
            <pv-card>
              <div class="pb-2 text-lg font-semibold">Rename Object Detection Model</div>
              <div class="pt-0">
                Enter a new name for the model "{{ showRenameDialog.model.nickname }}":
                <div class="pt-4">
                  <pv-text-field
                    v-model="showRenameDialog.newName"
                    hide-details
                    label="New Name"
                    variant="underlined"
                  />
                </div>
                <div class="flex justify-end pt-5 pr-0 pb-0">
                  <pv-button variant="danger" @click="showRenameDialog.show = false">Cancel</pv-button>
                  <pv-button variant="primary" @click="renameModel(showRenameDialog.model, showRenameDialog.newName)"
                    >Rename</pv-button
                  >
                </div>
              </div>
            </pv-card>
          </pv-dialog>
          <pv-dialog v-model="showInfo.show" width="600">
            <pv-card>
              <div class="pb-2 text-lg font-semibold">Object Detection Model Info</div>
              <div class="pt-0">
                <pv-button variant="passive" :icon="IconExport" block @click="openExportIndividualModelPrompt">
                  <span class="max-[351px]:hidden">Export Model</span>
                </pv-button>
                <a
                  ref="exportIndividualModel"
                  style="color: black; text-decoration: none; display: none"
                  :href="`http://${address}/api/objectdetection/exportIndividual?modelPath=${showInfo.model.modelPath.replace(
                    'file:',
                    ''
                  )}`"
                  :download="`${showInfo.model.nickname}_${showInfo.model.family}_${showInfo.model.version}_${showInfo.model.resolutionWidth}x${showInfo.model.resolutionHeight}_${showInfo.model.labels.join('_')}.${showInfo.model.family.toLowerCase()}`"
                  target="_blank"
                />
                <div class="pt-5">
                  <p>Model Path: {{ showInfo.model.modelPath }}</p>
                  <p>Model Nickname: {{ showInfo.model.nickname }}</p>
                  <p>Model Family: {{ showInfo.model.family }}</p>
                  <p>Model Version: {{ showInfo.model.version }}</p>
                  <p>Model Label(s): {{ showInfo.model.labels.join(", ") }}</p>
                  <p>Model Resolution: {{ showInfo.model.resolutionWidth }} x {{ showInfo.model.resolutionHeight }}</p>
                </div>
              </div>
            </pv-card>
          </pv-dialog>
        </div>
      </div>
    </div>

    <pv-delete-modal
      v-model="showNukeDialog"
      :on-backup="openExportPrompt"
      :on-confirm="nukeModels"
      title="Delete and Reset All Object Detection Models"
      description="This will delete ALL object detection models and re-extract the default object detection models. This action cannot be undone."
      expected-confirmation-text="Delete Models"
      delete-text="Delete all models"
    />
  </pv-card>
</template>

<style scoped>
.pv-table {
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
