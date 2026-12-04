<script setup lang="ts">
import { computed } from 'vue';

import { useLocale } from '../composables/useLocale';

interface Stop {
  title: string;
  emoji?: string;
  categoryLabel?: string;
  stayMinutes?: number;
  reason?: string;
}
interface Leg {
  km: number;
  minutes: number;
  mode: string;
  taxiMinutes?: number;
  taxiFare?: number;
}
interface Course {
  stops: Stop[];
  legs: Leg[];
  totalKm: number;
  totalMinutes: number;
  moveMinutes: number;
  stayMinutes: number;
  distanceSource?: string;
  routeNotice?: string;
}
const props = defineProps<{ course: Course }>();
const { t, locale } = useLocale();
const duration = (minutes = 0) => {
  const h = Math.floor(minutes / 60);
  const m = Math.round(minutes % 60);
  if (!h) return t('{m}분', { m });
  return m ? t('{h}시간 {m}분', { h, m }) : t('{h}시간', { h });
};
const taxi = (leg: Leg) =>
  leg.taxiMinutes
    ? `🚕 ${duration(leg.taxiMinutes)}${leg.taxiFare ? ` · ${t('약')} ${leg.taxiFare.toLocaleString(locale.value === 'en' ? 'en-US' : 'ko-KR')}${t('원')}` : ''}`
    : '';
const source = computed(() =>
  props.course.distanceSource === 'road'
    ? `🛣️ ${t('카카오 길찾기 실제 도로 거리로 TSP(비트마스킹 DP) 최단 순서를 계산했어요.')}`
    : `📏 ${t('길찾기를 쓸 수 없어 직선거리로 순서를 계산했어요.')}`,
);
</script>

<template>
  <dl class="ai-course__stats">
    <div>
      <dt>{{ t('장소') }}</dt>
      <dd>{{ t('{count}곳', { count: course.stops.length }) }}</dd>
    </div>
    <div>
      <dt>{{ t('총 이동') }}</dt>
      <dd>{{ course.totalKm.toFixed(1) }}km</dd>
    </div>
    <div>
      <dt>{{ t('예상 관광 시간') }}</dt>
      <dd>{{ duration(course.totalMinutes) }}</dd>
    </div>
  </dl>
  <p class="ai-course__breakdown muted">
    {{
      t('이동 {move} + 체류 {stay}', {
        move: duration(course.moveMinutes),
        stay: duration(course.stayMinutes),
      })
    }}
  </p>
  <p class="ai-course__source muted">
    {{ source }}{{ course.routeNotice ? ` (${course.routeNotice})` : '' }}
  </p>
  <ol class="ai-course__list">
    <template v-for="(stop, index) in course.stops" :key="`${stop.title}-${index}`">
      <li class="ai-course__stop">
        <span class="ai-course__num" aria-hidden="true">{{ index + 1 }}</span>
        <div class="ai-course__stop-body">
          <strong>{{ stop.emoji }} {{ stop.title }}</strong
          ><span class="muted"
            >{{ t(stop.categoryLabel || '')
            }}{{
              stop.stayMinutes ? ` · ${t('체류 {time}', { time: duration(stop.stayMinutes) })}` : ''
            }}</span
          >
          <p v-if="stop.reason" class="ai-course__reason">{{ stop.reason }}</p>
        </div>
      </li>
      <li v-if="course.legs[index]" class="ai-course__leg">
        <span aria-hidden="true">↓</span> {{ course.legs[index].km.toFixed(1) }}km ·
        {{ course.legs[index].mode === 'walk' ? '🚶' : '🚌' }}
        {{ duration(course.legs[index].minutes)
        }}<small v-if="taxi(course.legs[index])">{{ taxi(course.legs[index]) }}</small>
      </li>
    </template>
  </ol>
</template>
