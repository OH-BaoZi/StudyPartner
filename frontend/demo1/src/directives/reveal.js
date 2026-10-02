/**
 * v-reveal 指令 - 滚动进入视口时触发上滑显示动画
 *
 * 用法:
 *   v-reveal                    基础上滑
 *   v-reveal="0.2"              自定义延迟 (秒)
 *   v-reveal="'stagger'"        列表错峰 (需配合 v-reveal-group)
 *
 * 通过 IntersectionObserver 检测元素进入视口, 加上 .is-revealed 类触发 CSS 过渡。
 * 动画 CSS 在 common.scss 中定义 (.reveal-init / .is-revealed)。
 */
const observer =
  typeof window !== 'undefined' && 'IntersectionObserver' in window
    ? new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (entry.isIntersecting) {
              const el = entry.target
              const delay = el.__revealDelay__ || 0
              window.setTimeout(() => {
                el.classList.add('is-revealed')
              }, delay * 1000)
              observer.unobserve(el)
            }
          })
        },
        { threshold: 0.15, rootMargin: '0px 0px -10% 0px' }
      )
    : null

export default {
  mounted(el, binding) {
    if (!observer) {
      // 不支持时直接显示
      el.classList.add('is-revealed')
      return
    }

    // 读取延迟参数
    const delay =
      typeof binding.value === 'number'
        ? binding.value
        : parseFloat(el.dataset.revealDelay) || 0
    el.__revealDelay__ = delay

    el.classList.add('reveal-init')
    observer.observe(el)
  },
  unmounted(el) {
    if (observer) observer.unobserve(el)
  }
}
