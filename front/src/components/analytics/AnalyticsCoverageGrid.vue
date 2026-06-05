<script setup lang="ts">
import { computed } from 'vue'
import type { AnalyticsReportCoverageItemVO } from '@/types/analytics'

const props = withDefaults(
  defineProps<{
    items: AnalyticsReportCoverageItemVO[]
    selectedComplexOrgId?: number
    loading?: boolean
  }>(),
  {
    selectedComplexOrgId: undefined,
    loading: false,
  },
)

const emit = defineEmits<{
  select: [item: AnalyticsReportCoverageItemVO]
}>()

const generatedCount = computed(() => props.items.filter((item) => item.generated).length)
const totalCount = computed(() => props.items.length)

function formatGeneratedAt(value?: string | null) {
  if (!value) return '未生成'
  return value.replace('T', ' ').slice(0, 16)
}

function selectItem(item: AnalyticsReportCoverageItemVO) {
  emit('select', item)
}
</script>

<template>
  <section v-loading="loading" class="coverage-panel">
    <div class="coverage-panel__head">
      <div>
        <h3>小区报表覆盖</h3>
        <p>已生成 {{ generatedCount }} / {{ totalCount }}</p>
      </div>
      <el-tag :type="generatedCount === totalCount && totalCount > 0 ? 'success' : 'warning'" effect="dark">
        {{ generatedCount === totalCount && totalCount > 0 ? '全部完成' : '存在缺失' }}
      </el-tag>
    </div>

    <div v-if="!items.length" class="coverage-empty">暂无可查看的小区。</div>
    <div v-else class="coverage-grid">
      <button
        v-for="item in items"
        :key="item.complexOrgId"
        type="button"
        class="coverage-card"
        :class="{
          'coverage-card--active': item.complexOrgId === selectedComplexOrgId,
          'coverage-card--missing': !item.generated,
        }"
        :aria-pressed="item.complexOrgId === selectedComplexOrgId"
        @click="selectItem(item)"
      >
        <span class="coverage-card__status" :class="{ 'coverage-card__status--ok': item.generated }" />
        <span class="coverage-card__body">
          <strong>{{ item.complexOrgName || `小区 ${item.complexOrgId}` }}</strong>
          <small>{{ item.generated ? formatGeneratedAt(item.generatedAt) : '等待生成' }}</small>
        </span>
        <el-tag size="small" :type="item.generated ? 'success' : 'warning'" effect="plain">
          {{ item.generated ? '已生成' : '未生成' }}
        </el-tag>
      </button>
    </div>
  </section>
</template>

<style scoped>
.coverage-panel {
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 18px;
  background: rgba(5, 16, 29, 0.32);
  padding: 16px;
}

.coverage-panel__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.coverage-panel__head h3 {
  margin: 0;
  color: rgba(255, 255, 255, 0.92);
  font-family: var(--font-body);
  font-size: 15px;
  font-weight: 600;
}

.coverage-panel__head p {
  margin: 4px 0 0;
  color: rgba(255, 255, 255, 0.52);
  font-size: 12px;
}

.coverage-empty {
  border: 1px dashed rgba(255, 255, 255, 0.18);
  border-radius: 14px;
  padding: 18px;
  color: rgba(255, 255, 255, 0.58);
  font-size: 13px;
  text-align: center;
}

.coverage-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 10px;
}

.coverage-card {
  min-height: 72px;
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.045);
  padding: 12px;
  text-align: left;
  transition: border-color 0.2s ease, background 0.2s ease, transform 0.2s ease;
}

.coverage-card:hover,
.coverage-card--active {
  border-color: rgba(125, 211, 252, 0.58);
  background: rgba(14, 165, 233, 0.12);
  transform: translateY(-1px);
}

.coverage-card--missing {
  border-color: rgba(251, 191, 36, 0.28);
}

.coverage-card__status {
  width: 9px;
  height: 36px;
  border-radius: 999px;
  background: #f59e0b;
}

.coverage-card__status--ok {
  background: #22c55e;
}

.coverage-card__body {
  min-width: 0;
}

.coverage-card__body strong {
  display: block;
  overflow: hidden;
  color: rgba(255, 255, 255, 0.9);
  font-size: 14px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.coverage-card__body small {
  display: block;
  margin-top: 4px;
  color: rgba(255, 255, 255, 0.5);
  font-size: 12px;
}
</style>
