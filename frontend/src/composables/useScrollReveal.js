import { useIntersectionObserver } from '@vueuse/core'
import { ref } from 'vue'

/**
 * 滚动触发入场动画 — 元素进入视口时添加 animate.css 动画类
 * @param {object} options
 * @param {number} options.threshold — 可见比例阈值（默认 0.1）
 * @param {string} options.animationClass — animate.css 动画类名（默认 animate__fadeInUp）
 * @returns {{ target: import('vue').Ref<HTMLElement|null>, revealed: import('vue').Ref<boolean>, animationClass: string }}
 */
export function useScrollReveal(options = {}) {
  const { threshold = 0.1, animationClass = 'animate__fadeInUp' } = options
  const target = ref(null)
  const revealed = ref(false)

  const { stop } = useIntersectionObserver(target, ([{ isIntersecting }]) => {
    if (isIntersecting && !revealed.value) {
      revealed.value = true
      stop()
    }
  }, { threshold })

  return { target, revealed, animationClass }
}
