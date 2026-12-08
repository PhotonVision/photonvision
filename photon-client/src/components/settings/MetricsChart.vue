<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, watch, useTemplateRef } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { useTheme, type ThemeColors } from "@/composables/useTheme";

// Color  -  original        (adjusted)
// blue   -   59, 130, 246   (r:  92, g: 154, b: 255)
// purple -  154, 100, 180   (r: 167, g: 104, b: 196)
// green  -   65, 181, 127   (r:  75, g: 209, b: 147)
// red    -  238, 102, 102   (r: 238, g: 102, b: 102)
const colors = {
  "blue-light": { r: 255, g: 216, b: 67 },
  "blue-dark": { r: 92, g: 154, b: 255 },
  "purple-light": { r: 255, g: 216, b: 67 },
  "purple-dark": { r: 167, g: 104, b: 196 },
  "red-light": { r: 255, g: 216, b: 67 },
  "red-dark": { r: 238, g: 102, b: 102 },
  "green-light": { r: 255, g: 216, b: 67 },
  "green-dark": { r: 75, g: 209, b: 147 }
};
const DEFAULT_COLOR = "blue";
const FMS_LIMIT_MBPS = 7;

const typeLabels = {
  percentage: "%",
  temperature: "°C",
  mb: " Mb/s"
};

const theme = useTheme();

const themeColors = computed<ThemeColors>(() => theme.colors.value);
const chartRef = useTemplateRef("chartRef");
type EChartsInstance = import("echarts/core").ECharts;
let chart: EChartsInstance | null = null;

interface TooltipSeriesParam {
  value: [number, number];
}

const getOptions = (data: ChartData[] = []) => {
  const now = Date.now();
  return {
    title: {
      show: false
    },
    tooltip: {
      trigger: "axis",
      confine: true,
      formatter: (params: TooltipSeriesParam[]) => {
        const p = Array.isArray(params) ? params[0] : params;
        const value = p.value[1];
        const time = new Date(p.value[0]).toLocaleTimeString([], { hour12: false });
        const precision = props.type === "mb" ? 3 : props.type === "percentage" ? 1 : 2;
        const hasValue = value !== -1;
        const overLimit = props.type === "mb" && value >= FMS_LIMIT_MBPS;
        const errorColor = "color: var(--color-red-400);";

        const valueText = hasValue ? `${value.toFixed(precision)}${typeLabels[props.type]}` : "---";
        let tooltip = `<div><span style="font-weight: 600; ${overLimit ? errorColor : ""}">${valueText}</span> <span style="opacity: 0.6;">at ${time}</span></div>`;

        if (props.type === "mb" && hasValue) {
          tooltip += overLimit
            ? `<div style="font-size: 12px; ${errorColor}">Over FMS limit</div>`
            : `<div style="font-size: 12px; opacity: 0.6;">${Math.round((value / FMS_LIMIT_MBPS) * 100)}% of ${FMS_LIMIT_MBPS} Mb/s FMS limit</div>`;
        }

        return tooltip;
      },
      backgroundColor: themeColors.value.background,
      extraCssText: "border-color: #ffffff14;",
      textStyle: {
        color: themeColors.value.onBackground,
        fontFamily: "var(--font-family-sans)"
      },
      axisPointer: {
        animation: false
      }
    },
    grid: {
      top: 0,
      bottom: 10,
      left: 0,
      right: 50,
      containLabel: false
    },
    xAxis: {
      type: "time",
      splitLine: {
        show: true,
        lineStyle: {
          color: "#ffffff18"
        }
      },
      splitNumber: 4,
      min: now - 55 * 1000,
      axisLine: {
        lineStyle: {
          color: theme.isDark.value ? "#777" : "#aaa"
        }
      },
      axisLabel: {
        align: "left",
        color: theme.isDark.value ? "#ddd" : "#fff",
        formatter: (value: number) => {
          const date = new Date(value);
          return date.toLocaleTimeString([], {
            hour: "2-digit",
            minute: "2-digit",
            second: "2-digit",
            hour12: false
          });
        }
      }
    },
    yAxis: {
      type: "value",
      position: "right",
      min:
        props.min ??
        function (value: { min: number; max: number }) {
          return Math.max(0, (value.min - 10) | 0);
        },
      max:
        props.max ??
        function (value: { min: number; max: number }) {
          return (value.max + 10) | 0;
        },
      splitNumber: 2,
      splitLine: {
        show: true,
        lineStyle: {
          color: "#ffffff18"
        }
      },
      axisLabel: {
        color: theme.isDark.value ? "#ddd" : "#fff",
        verticalAlignMaxLabel: "top",
        verticalAlignMinLabel: "bottom"
      }
    },
    series: getSeries(data),
    animation: false
  };
};

const getSeries = (data: ChartData[] = []) => {
  const color = colors[`${props.color ?? DEFAULT_COLOR}-${theme.isDark.value ? "dark" : "light"}`];
  return [
    {
      type: "line",
      showSymbol: false,
      data: data.map((d) => [d.time, d.value]),
      markLine:
        props.type === "mb"
          ? {
              symbol: "none",
              lineStyle: {
                color: "red",
                width: 1
              },
              label: {
                show: false
              },
              data: [{ yAxis: FMS_LIMIT_MBPS }]
            }
          : null,
      lineStyle: {
        width: 1.5,
        color: theme.isDark.value ? `rgb(${color.r}, ${color.g}, ${color.b})` : themeColors.value.primary
      },
      areaStyle: {
        color: {
          type: "linear",
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            {
              offset: 0,
              color: theme.isDark.value
                ? `rgba(${color.r}, ${color.g}, ${color.b}, 0.15)`
                : `${themeColors.value.primary}40`
            },
            {
              offset: 1,
              color: theme.isDark.value
                ? `rgba(${color.r}, ${color.g}, ${color.b}, 0.15)`
                : `${themeColors.value.primary}40`
            }
          ]
        }
      }
    }
  ];
};

interface ChartData {
  time: number;
  value: number;
}

// Type options: "percentage", "temperature", "mb"
const props = defineProps<{
  data: ChartData[];
  type: keyof typeof typeLabels;
  min?: number;
  max?: number;
  color?: "red" | "green" | "blue" | "purple";
}>();

onMounted(async () => {
  const echarts = await import("echarts/core");
  const { LineChart } = await import("echarts/charts");
  const { GridComponent, TooltipComponent, TitleComponent, MarkLineComponent } = await import("echarts/components");
  const { CanvasRenderer } = await import("echarts/renderers");
  echarts.use([GridComponent, TooltipComponent, TitleComponent, MarkLineComponent, LineChart, CanvasRenderer]);

  chart = echarts.init(chartRef.value);
  chart.setOption(getOptions(props.data));
});

onBeforeUnmount(() => {
  chart?.dispose();
});

useResizeObserver(chartRef, () => chart?.resize());

watch(
  () => props.data,
  (data) => {
    chart?.setOption(getOptions(data));
  },
  { deep: true }
);

watch(
  () => [theme.isDark.value, themeColors.value.background, themeColors.value.onBackground, themeColors.value.primary],
  () => {
    chart?.setOption(getOptions(props.data));
  }
);
</script>

<template>
  <div ref="chartRef"></div>
</template>

<style scoped>
div {
  flex: 1 1 0;
  min-height: 100px;
  overflow: clip;
  width: calc(100% + 20px);
  margin-right: -20px;
  max-width: calc(50vw);
}
</style>
