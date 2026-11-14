<template>
<div v-if="citations && citations.length" class="citations">
  <button
    type="button"
    class="citations-trigger"
    aria-haspopup="dialog"
    :aria-expanded="drawerVisible"
    @click="drawerVisible = true"
  >
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
      <path d="M14 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9z" />
      <path d="M14 3v6h6M8 13h8M8 17h6" />
    </svg>
    <span>{{ title }}</span>
    <span class="citations-count">{{ citations.length }}</span>
    <span class="citations-trigger-label">查看材料</span>
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
      <path d="m9 5 7 7-7 7" />
    </svg>
  </button>
  <el-drawer
    v-model="drawerVisible"
    class="citations-drawer"
    :title="title"
    direction="rtl"
    size="min(480px, 100vw)"
    append-to-body
    destroy-on-close
  >
    <template #header="{ titleId }">
      <div class="citations-title">
        <h2 :id="titleId">{{ title }}</h2>
        <span class="citations-count">{{ citations.length }}</span>
      </div>
    </template>
    <p class="citations-hint">查看材料来源及相关摘录</p>
    <div class="citations-list">
      <article
        v-for="c in citations"
        :key="(c.id ?? 'x') + '-' + c.index"
        class="citation-card"
      >
        <div class="citation-head">
          <span class="citation-index">[{{ c.index }}]</span>
          <a v-if="safeSourceUrl(c.sourceUrl)" class="citation-title" :href="safeSourceUrl(c.sourceUrl)" target="_blank" rel="noopener noreferrer">
            {{ c.title || '未命名资料' }}
          </a>
          <span v-else class="citation-title">{{ c.title || '未命名资料' }}</span>
          <button
            v-if="c.snippet"
            type="button"
            class="citation-toggle"
            :aria-expanded="!!expandedCitations[c.index]"
            @click="toggleCitation(c.index)"
          >
            {{ expandedCitations[c.index] ? '收起摘录' : '查看摘录' }}
          </button>
        </div>
        <div v-if="typeLabel(c.materialType) || c.difficulty" class="citation-meta">
          <span v-if="typeLabel(c.materialType)" class="citation-tag">{{ typeLabel(c.materialType) }}</span>
          <span v-if="c.difficulty" class="citation-tag">难度{{ c.difficulty }}</span>
        </div>
        <div v-if="c.source" class="citation-source">来源：{{ c.source }}</div>
        <div v-if="c.snippet && expandedCitations[c.index]" class="citation-snippet">{{ c.snippet }}</div>
      </article>
    </div>
  </el-drawer>
</div>
</template>

<script setup>
// @ts-check
import { computed, ref } from 'vue'
import { ElDrawer } from 'element-plus'
import 'element-plus/es/components/drawer/style/css'
import { citationsTitle, typeLabel } from '@/utils/chatPresentation'
const props = defineProps({ citations: { type: /** @type {import('vue').PropType<import('@/types/learning').Citation[]>} */ (Array), default: () => [] }, content: { type: String, default: '' } })
const title = computed(() => citationsTitle(props))
const drawerVisible = ref(false)
const expandedCitations = ref(/** @type {Record<number, boolean>} */ ({}))
const toggleCitation = (index) => { expandedCitations.value[index] = !expandedCitations.value[index] }
const safeSourceUrl = (url) => url && /^https?:\/\//i.test(url) ? url : undefined
</script>

<!-- 抽屉挂载到 body，样式独立于 .chat-page 容器。 -->
<style lang="scss" src="./chatCitations.scss"></style>
