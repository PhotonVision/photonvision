import { breakpointsTailwind, useBreakpoints } from "@vueuse/core";

export const useCustomBreakpoints = () => {
  return useBreakpoints({ ...breakpointsTailwind, "3xl": 2000 });
};
