<script setup lang="ts">
import IconContentSave from "~icons/mdi/content-save";
import IconCancel from "~icons/mdi/cancel";
import IconPencil from "~icons/mdi/pencil";
import IconTrashCanOutline from "~icons/mdi/trash-can-outline";
import { useCameraSettingsStore } from "@/stores/settings/CameraSettingsStore";
import { useStateStore } from "@/stores/StateStore";
import { computed, ref, watchEffect } from "vue";
import { PlaceholderCameraSettings, type CameraSettingsChangeRequest, ValidQuirks } from "@/types/SettingTypes";
import { axiosPost } from "@/lib/PhotonUtils";
import { WebsocketPipelineType } from "@/types/WebsocketDataTypes";
import type { SelectItem } from "@/components/common/form/pv-select.vue";

// Common RegEx used for naming cameras
const nameChangeRegex = /^[A-Za-z0-9_ \-)(]*[A-Za-z0-9][A-Za-z0-9_ \-)(.]*$/;

// Camera Name Edit
const isCameraNameEdit = ref(false);
const currentCameraName = ref(useCameraSettingsStore().currentCameraSettings.nickname);
const startCameraNameEdit = () => {
  currentCameraName.value = useCameraSettingsStore().currentCameraSettings.nickname;
  isCameraNameEdit.value = true;
};
const checkCameraName = (name: string): string | boolean => {
  if (!nameChangeRegex.test(name))
    return "A camera name can only contain letters, numbers, spaces, underscores, hyphens, parenthesis, and periods";
  if (useCameraSettingsStore().cameraNames.some((cameraName) => cameraName === name))
    return "This camera name has already been used";

  return true;
};
const saveCameraNameEdit = (newName: string) => {
  useCameraSettingsStore()
    .changeCameraNickname(newName, false)
    .then((response) => {
      useStateStore().showSnackbarMessage({ color: "success", message: response.data.text || response.data });
      useCameraSettingsStore().currentCameraSettings.nickname = newName;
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
      currentCameraName.value = useCameraSettingsStore().currentCameraSettings.nickname;
    })
    .finally(() => (isCameraNameEdit.value = false));
};
const cancelCameraNameEdit = () => {
  isCameraNameEdit.value = false;
  currentCameraName.value = useCameraSettingsStore().currentCameraSettings.nickname;
};

const tempSettingsStruct = ref<CameraSettingsChangeRequest>({
  fov: useCameraSettingsStore().currentCameraSettings.fov.value,
  quirksToChange: Object.assign({}, useCameraSettingsStore().currentCameraSettings.cameraQuirks.quirks)
});
const focusMode = computed<boolean>({
  get: () => useCameraSettingsStore().isFocusMode,
  set: (v) =>
    useCameraSettingsStore().changeCurrentPipelineIndex(
      v ? WebsocketPipelineType.FocusCamera : useCameraSettingsStore().currentCameraSettings.lastPipelineIndex || 0,
      true
    )
});
const arducamSelectWrapper = computed<number>({
  get: () => {
    if (tempSettingsStruct.value.quirksToChange.ArduOV9281Controls) return 1;
    else if (tempSettingsStruct.value.quirksToChange.ArduOV2311Controls) return 2;
    else if (tempSettingsStruct.value.quirksToChange.ArduOV9782Controls) return 3;
    else return 0;
  },
  set: (v) => {
    switch (v) {
      case 1:
        tempSettingsStruct.value.quirksToChange.ArduOV9281Controls = true;
        tempSettingsStruct.value.quirksToChange.ArduOV2311Controls = false;
        tempSettingsStruct.value.quirksToChange.ArduOV9782Controls = false;
        break;
      case 2:
        tempSettingsStruct.value.quirksToChange.ArduOV9281Controls = false;
        tempSettingsStruct.value.quirksToChange.ArduOV2311Controls = true;
        tempSettingsStruct.value.quirksToChange.ArduOV9782Controls = false;
        break;
      case 3:
        tempSettingsStruct.value.quirksToChange.ArduOV9281Controls = false;
        tempSettingsStruct.value.quirksToChange.ArduOV2311Controls = false;
        tempSettingsStruct.value.quirksToChange.ArduOV9782Controls = true;
        break;
      default:
        tempSettingsStruct.value.quirksToChange.ArduOV9281Controls = false;
        tempSettingsStruct.value.quirksToChange.ArduOV2311Controls = false;
        tempSettingsStruct.value.quirksToChange.ArduOV9782Controls = false;
        break;
    }
  }
});

const currentCameraIsArducam = computed<boolean>(
  () => useCameraSettingsStore().currentCameraSettings.cameraQuirks.quirks.ArduCamCamera
);

const settingsHaveChanged = (): boolean => {
  const a = tempSettingsStruct.value;
  const b = useCameraSettingsStore().currentCameraSettings;

  for (const quirk of Object.values(ValidQuirks)) {
    if (a.quirksToChange[quirk] !== b.cameraQuirks.quirks[quirk]) return true;
  }

  return a.fov !== b.fov.value;
};

const resetTempSettingsStruct = () => {
  tempSettingsStruct.value.fov = useCameraSettingsStore().currentCameraSettings.fov.value;
  tempSettingsStruct.value.quirksToChange = Object.assign(
    {},
    useCameraSettingsStore().currentCameraSettings.cameraQuirks.quirks
  );
};

const saveCameraSettings = () => {
  useCameraSettingsStore()
    .updateCameraSettings(tempSettingsStruct.value)
    .then((response) => {
      useStateStore().showSnackbarMessage({ color: "success", message: response.data.text || response.data });

      // Update the local settings cause the backend checked their validity. Assign is to deref value
      useCameraSettingsStore().currentCameraSettings.fov.value = tempSettingsStruct.value.fov;
      useCameraSettingsStore().currentCameraSettings.cameraQuirks.quirks = Object.assign(
        {},
        tempSettingsStruct.value.quirksToChange
      );
    })
    .catch((error) => {
      resetTempSettingsStruct();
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

watchEffect(() => {
  // Reset temp settings on remote camera settings change
  resetTempSettingsStruct();
});

const showDeleteCamera = ref(false);
const deleteThisCamera = async () => {
  const cameraUniqueName = useStateStore().currentCameraUniqueName;
  if (!(await axiosPost("utils/nukeOneCamera", "delete this camera", { cameraUniqueName }))) return;

  const cameraStore = useCameraSettingsStore();
  delete cameraStore.cameras[cameraUniqueName];
  useStateStore().currentCameraUniqueName = Object.keys(cameraStore.cameras)[0] ?? PlaceholderCameraSettings.uniqueName;
};
const wrappedCameras = computed<SelectItem<string>[]>(() =>
  Object.keys(useCameraSettingsStore().cameras).map((cameraUniqueName) => ({
    name: useCameraSettingsStore().cameras[cameraUniqueName].nickname,
    value: cameraUniqueName
  }))
);
</script>

<template>
  <pv-card class="mb-2">
    <div class="pb-2 text-xl font-semibold">Camera Settings</div>
    <div class="pt-1 pb-4">
      <div class="flex flex-wrap">
        <div class="w-5/6 p-0">
          <pv-select
            v-if="!isCameraNameEdit"
            v-model="useStateStore().currentCameraUniqueName"
            label="Camera"
            :items="wrappedCameras"
            :select-cols="8"
          />
          <pv-input
            v-else
            v-model="currentCameraName"
            :input-cols="12 - 3"
            :rules="[(v) => typeof v === 'string' && checkCameraName(v)]"
            label="Camera"
            @onEnter="saveCameraNameEdit"
            @onEscape="cancelCameraNameEdit"
          />
        </div>
        <div class="flex w-1/6 items-center justify-center">
          <div v-if="isCameraNameEdit" style="display: flex; gap: 14px">
            <pv-tooltipped-icon
              :icon="IconContentSave"
              color="#c5c5c5"
              :disabled="checkCameraName(currentCameraName) !== true"
              @click="() => saveCameraNameEdit(currentCameraName)"
            />
            <pv-tooltipped-icon :icon="IconCancel" color="red-darken-2" @click="cancelCameraNameEdit" />
          </div>
          <pv-tooltipped-icon
            v-else
            color="#c5c5c5"
            :icon="IconPencil"
            tooltip="Edit Camera Name"
            @click="startCameraNameEdit"
          />
        </div>
      </div>
      <pv-number-input
        v-model="tempSettingsStruct.fov"
        :tooltip="
          !useCameraSettingsStore().currentCameraSettings.fov.managedByVendor
            ? 'Field of view (in degrees) of the camera measured across the diagonal of the frame, in a video mode which covers the whole sensor area.'
            : 'This setting is managed by a vendor'
        "
        label="Maximum Diagonal FOV"
        :disabled="useCameraSettingsStore().currentCameraSettings.fov.managedByVendor"
        :label-cols="4"
      />
      <pv-select
        v-show="currentCameraIsArducam"
        v-model="arducamSelectWrapper"
        label="Arducam Model"
        :items="[
          { name: 'None', value: 0 },
          { name: 'OV9281', value: 1 },
          { name: 'OV2311', value: 2 },
          { name: 'OV9782', value: 3 }
        ]"
        :select-cols="8"
      />
      <pv-switch
        v-model="focusMode"
        tooltip="Enable Focus Mode to start focusing the lens on your camera"
        label="Focus Mode"
      />
    </div>
    <div class="grid gap-3 sm:grid-cols-2">
      <pv-button
        variant="primary"
        :icon="IconContentSave"
        block
        :disabled="!settingsHaveChanged()"
        @click="saveCameraSettings"
      >
        Save Changes
      </pv-button>
      <pv-button variant="danger" :icon="IconTrashCanOutline" block @click="() => (showDeleteCamera = true)">
        Delete Camera
      </pv-button>
    </div>
    <pv-delete-modal
      v-model="showDeleteCamera"
      title="Delete Camera"
      :description="`Are you sure you want to delete the camera '${useCameraSettingsStore().currentCameraSettings.nickname}'? This action cannot be undone.`"
      :expected-confirmation-text="useCameraSettingsStore().currentCameraSettings.nickname"
      :on-confirm="deleteThisCamera"
    />
  </pv-card>
</template>
