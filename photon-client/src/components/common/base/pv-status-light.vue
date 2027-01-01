<script setup lang="ts">
import { computed } from "vue";
import { type PvColor, useThemeColor } from "../../../lib/ComponentUtils";

const props = withDefaults(
  defineProps<{
    color?: PvColor;
    hollow?: boolean;
  }>(),
  {
    color: "primary",
    hollow: false
  }
);

const { solid } = useThemeColor(() => props.color);
const lightStyle = computed(() => ({ "--pv-status-light-color": solid.value }));
</script>

<template>
  <span :style="lightStyle" class="inline-flex items-center gap-2 align-middle text-sm leading-6 whitespace-nowrap">
    <span
      :class="[
        'size-3 shrink-0 rounded-full',
        hollow ? 'border-2 border-(--pv-status-light-color)' : 'bg-(--pv-status-light-color)'
      ]"
      aria-hidden="true"
    />
    <slot />
  </span>
</template>
