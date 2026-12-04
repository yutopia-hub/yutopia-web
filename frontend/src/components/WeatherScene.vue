<script setup lang="ts">
import { computed } from 'vue';

import { useLocale } from '../composables/useLocale';
import '../styles/weather-scene.css';

interface Weather {
  kind: string;
  isNight?: boolean;
  temperature: number;
  feelsLike?: number;
  humidity?: number | null;
  windSpeed?: number;
  place?: string;
}
const props = defineProps<{ weather: Weather; reason?: string; regionName?: string }>();
const { t } = useLocale();
const icons: Record<string, string> = {
  clear: '☀️',
  cloudy: '⛅',
  overcast: '☁️',
  fog: '🌫️',
  rain: '🌧️',
  snow: '❄️',
  thunder: '⛈️',
};
const labels: Record<string, string> = {
  clear: '맑음',
  cloudy: '구름 조금',
  overcast: '흐림',
  fog: '안개',
  rain: '비',
  snow: '눈',
  thunder: '천둥번개',
};
const kind = computed(() => (labels[props.weather.kind] ? props.weather.kind : 'clear'));
const facts = computed(() =>
  [
    `${t('체감')} ${Math.round(props.weather.feelsLike ?? props.weather.temperature)}°`,
    props.weather.humidity != null ? `${t('습도')} ${props.weather.humidity}%` : '',
    `${t('바람')} ${(props.weather.windSpeed ?? 0).toFixed(1)}m/s`,
  ].filter(Boolean),
);
</script>

<template>
  <section
    class="ws"
    :data-kind="kind"
    :data-night="Boolean(weather.isNight)"
    :aria-label="t('현재 날씨')"
  >
    <div class="ws-sky" aria-hidden="true">
      <i
        v-for="n in kind === 'rain' || kind === 'thunder' ? 24 : kind === 'snow' ? 18 : 2"
        :key="n"
        :class="
          kind === 'snow'
            ? 'ws-flake'
            : kind === 'rain' || kind === 'thunder'
              ? 'ws-drop'
              : 'ws-cloud'
        "
        :style="{ '--x': `${(n * 37) % 100}%`, '--delay': `${-(n % 8)}s` }"
      />
    </div>
    <div class="ws-info">
      <span class="ws-where">📍 {{ regionName || weather.place || '' }}</span>
      <div class="ws-main">
        <strong class="ws-temp">{{ Math.round(weather.temperature) }}°</strong
        ><span class="ws-label">{{ icons[kind] }} {{ t(labels[kind]) }}</span>
      </div>
      <span class="ws-facts">{{ facts.join(' · ') }}</span>
    </div>
    <p v-if="reason" class="ws-reason">{{ t(reason) }}</p>
  </section>
</template>
