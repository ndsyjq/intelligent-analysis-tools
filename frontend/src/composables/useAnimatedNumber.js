import { useTransition } from '@vueuse/core'
import { computed } from 'vue'

/**
 * 数字滚动动画 — 从 0 平滑过渡到目标值
 * @param {import('vue').Ref<number>|import('vue').ComputedRef<number>} source — 目标数值
 * @param {object} options
 * @param {number} options.duration — 动画时长 ms（默认 1000）
 * @param {number} options.delay — 延迟启动 ms（默认 0）
 * @returns {import('vue').ComputedRef<number>}
 */
export function useAnimatedNumber(source, options = {}) {
  const { duration = 1000, delay = 0 } = options
  const output = useTransition(source, { duration, delay })
  return computed(() => Math.round(output.value))
}
