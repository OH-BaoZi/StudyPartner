<template>
<div v-if="citations && citations.length" class="citations">
  <div class="citations-title">
    <span>{{ citationsTitle({ citations, content }) }}</span>
    <span class="citations-count">{{ citations.length }}</span>
  </div>
  <div
    v-for="c in citations"
    :key="(c.id ?? 'x') + '-' + c.index"
    class="citation-card"
    :class="{ linked: !!c.sourceUrl }"
    @click="openCitation(c)"
  >
    <div class="citation-head">
      <span class="citation-index">[{{ c.index }}]</span>
      <span class="citation-title">{{ c.title || '未命名资料' }}</span>
      <span v-if="typeLabel(c.materialType)" class="citation-tag">{{
        typeLabel(c.materialType)
      }}</span>
      <span v-if="c.difficulty" class="citation-tag">难度{{ c.difficulty }}</span>
      <span
        v-if="c.snippet"
        class="citation-toggle"
        @click.stop="toggleCitation(c.index)"
      >
        {{ expandedCitations[c.index] ? '收起' : '摘录' }}
      </span>
    </div>
    <div v-if="c.source" class="citation-source">来源：{{ c.source }}</div>
    <div
      v-if="c.snippet && expandedCitations[c.index]"
      class="citation-snippet"
    >
      {{ c.snippet }}
    </div>
  </div>
</div>
</template>

<script setup>
// @ts-check
import { ref } from 'vue'
import { citationsTitle, typeLabel } from '@/utils/chatPresentation'
defineProps({ citations: { type: /** @type {import('vue').PropType<import('@/types/learning').Citation[]>} */ (Array), default: () => [] }, content: { type: String, default: '' } })
const expandedCitations = ref(/** @type {Record<number, boolean>} */ ({}))
const toggleCitation = (index) => { expandedCitations.value[index] = !expandedCitations.value[index] }
const openCitation = (citation) => {
  if (citation.sourceUrl && /^https?:\/\//i.test(citation.sourceUrl)) window.open(citation.sourceUrl, '_blank', 'noopener,noreferrer')
  else toggleCitation(citation.index)
}
</script>
