<template>
  <div class="word-flow" aria-hidden="true">
    <div ref="viewportRef" class="word-flow-viewport">
      <div v-if="field" class="word-flow-field" :style="field.style">
        <div v-for="lane in field.lanes" :key="lane.id" class="word-flow-lane">
          <div class="word-flow-track" :style="lane.style">
            <div v-for="copy in 2" :key="copy" class="word-flow-group">
              <span v-for="item in lane.words" :key="item.id" class="flow-word" :class="item.fontClass" :style="item.style">
                {{ item.displayWord }}
              </span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const words = [
  'explore', 'practice', 'achieve', 'discover', 'improve', 'inspire',
  'knowledge', 'progress', 'confidence', 'curiosity', 'imagine', 'focus',
  'challenge', 'understand', 'create', 'connect', 'learn', 'grow',
  'express', 'reflect', 'listen', 'read', 'write', 'speak',
  'review', 'remember', 'develop', 'purpose', 'effort', 'success',
  'future', 'balance', 'potential', 'resilience', 'perspective', 'opportunity',
  'analyze', 'evaluate', 'compare', 'explain', 'summarize', 'translate',
  'vocabulary', 'grammar', 'fluency', 'accuracy', 'meaning', 'context',
  'sentence', 'paragraph', 'passage', 'dialogue', 'pronounce', 'communicate',
  'academic', 'creative', 'logical', 'patient', 'consistent', 'independent',
  'strategy', 'method', 'approach', 'resource', 'evidence', 'insight',
  'motivation', 'discipline', 'attention', 'memory', 'skill', 'habit'
]
const rainbowColors = ['#ef4444', '#f97316', '#eab308', '#22c55e', '#06b6d4', '#3b82f6', '#8b5cf6']
const wordColors = words.map(() => rainbowColors[Math.floor(Math.random() * rainbowColors.length)])
// 使用与示例一致的数学字母字形；斜体 h 和部分花体字母位于独立的 Unicode 区段。
const fontVariants = [
  { name: 'sans-italic', uppercase: 0x1d608, lowercase: 0x1d622, overrides: {} },
  { name: 'serif-italic', uppercase: 0x1d434, lowercase: 0x1d44e, overrides: { h: 'ℎ' } },
  { name: 'bold-italic', uppercase: 0x1d468, lowercase: 0x1d482, overrides: {} },
  {
    name: 'script', uppercase: 0x1d49c, lowercase: 0x1d4b6,
    overrides: { B: 'ℬ', E: 'ℰ', F: 'ℱ', H: 'ℋ', I: 'ℐ', L: 'ℒ', M: 'ℳ', R: 'ℛ', e: 'ℯ', g: 'ℊ', o: 'ℴ' }
  },
  { name: 'bold-script', uppercase: 0x1d4d0, lowercase: 0x1d4ea, overrides: {} }
]
const styledWords = words.map((word, index) => {
  const font = fontVariants[index % fontVariants.length]
  return {
    fontClass: `flow-word--${font.name}`,
    displayWord: word.replace(/[A-Za-z]/g, letter => {
      const uppercase = letter <= 'Z'
      const start = uppercase ? font.uppercase : font.lowercase
      return font.overrides[letter] || String.fromCodePoint(start + letter.charCodeAt(0) - (uppercase ? 65 : 97))
    })
  }
})
const viewportRef = ref(null)
const viewportSize = ref({ width: 0, height: 0 })
let resizeObserver

const field = computed(() => {
  const { width, height } = viewportSize.value
  if (!width || !height) return null

  const mobile = width <= 768
  const laneHeight = mobile ? 72 : 88
  const angle = 35 * Math.PI / 180
  // 将视口投影到倾斜前的平面，四周再预留一条轨道，覆盖全部边角。
  const fieldWidth = Math.ceil(width * Math.cos(angle) + height * Math.sin(angle)) + laneHeight * 2
  const laneCount = Math.ceil((width * Math.sin(angle) + height * Math.cos(angle)) / laneHeight) + 2
  const wordsPerLane = Math.max(6, Math.ceil(fieldWidth / (mobile ? 150 : 190)))

  return {
    style: {
      width: `${fieldWidth}px`,
      height: `${laneCount * laneHeight}px`,
      '--lane-height': `${laneHeight}px`,
      '--word-gap': mobile ? '64px' : '84px',
      '--group-width': `${fieldWidth}px`
    },
    lanes: Array.from({ length: laneCount }, (_, laneIndex) => {
      const duration = (mobile ? 44 : 60) + (laneIndex % 3) * 6
      return {
        id: laneIndex,
        style: {
          '--duration': `${duration}s`,
          '--delay': `${-duration * ((laneIndex * 0.61803398875 + 0.5) % 1)}s`
        },
        words: Array.from({ length: wordsPerLane }, (_, wordIndex) => {
          const index = (laneIndex * wordsPerLane + wordIndex) % words.length
          return {
            id: wordIndex,
            ...styledWords[index],
            style: {
              // 同一个单词及其循环副本使用相同颜色，窗口变化时也保持稳定。
              color: wordColors[index],
              fontSize: `${mobile ? 23 + (index % 3) * 3 : 26 + (index % 4) * 6}px`
            }
          }
        })
      }
    })
  }
})

onMounted(() => {
  resizeObserver = new ResizeObserver(([entry]) => {
    const { width, height } = entry.contentRect
    if (width > 0 && height > 0) viewportSize.value = { width, height }
  })
  resizeObserver.observe(viewportRef.value)
})

onBeforeUnmount(() => resizeObserver?.disconnect())
</script>

<style scoped>
.word-flow {
  position: fixed;
  inset: 0;
  z-index: 0;
  overflow: hidden;
  pointer-events: none;
  user-select: none;
}

.word-flow-viewport {
  position: absolute;
  inset: 0;
  height: 100%;
  overflow: hidden;
}

/* 浅灰蒙层柔化彩色背景，正文和控件位于更上层。 */
.word-flow-viewport::after {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 1;
  background: rgba(244, 245, 247, 0.35);
}

.word-flow-field {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%) rotate(-35deg);
}

.word-flow-lane {
  display: flex;
  align-items: center;
  height: var(--lane-height);
  overflow: hidden;
}

.word-flow-track {
  display: flex;
  width: max-content;
  flex-shrink: 0;
  /* 同轨道共用一个动画，间距由布局保证，循环接缝也不会追尾。 */
  animation: word-flow-drift var(--duration) var(--delay) linear infinite;
}

.word-flow-group {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex: 0 0 auto;
  min-width: var(--group-width);
  gap: var(--word-gap);
  padding-right: var(--word-gap);
}

.flow-word {
  display: block;
  flex-shrink: 0;
  font-family: 'Cambria Math', 'STIX Two Math', 'Noto Sans Math', math, serif;
  font-weight: 400;
  line-height: 1.2;
  letter-spacing: 0.04em;
  white-space: nowrap;
  opacity: 0.18;
}

.flow-word--script,
.flow-word--bold-script {
  letter-spacing: 0.015em;
}

@keyframes word-flow-drift {
  from {
    transform: translate3d(-50%, 0, 0);
  }
  to {
    transform: translate3d(0, 0, 0);
  }
}

@media (prefers-reduced-motion: reduce) {
  .word-flow {
    display: none;
  }
}
</style>
