<script setup lang="ts">
import { useSettingsStore } from "@/stores/settings/GeneralSettingsStore";
</script>

<template>
  <pv-card class="mb-3 flex flex-col gap-4">
    <div class="text-xl font-semibold">LED Control</div>
    <pv-slider
      v-model="useSettingsStore().lighting.brightness"
      label="Brightness"
      :min="0"
      :max="100"
      @update:modelValue="(args) => useSettingsStore().changeLEDBrightness(args)"
    />
  </pv-card>
</template>
