<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import { hasKakaoKey, keepMapFitted, loadKakaoMap } from '../api/kakaoMap.js';
import {
  getPlaceDetail,
  getPlaceImages,
  getPlaceInfo,
  getPlaceIntro,
  getPetInfo,
  hasPosition,
  IS_TOUR_MOCK,
} from '../api/tourApi.js';
import { getCurrentWeather } from '../api/weatherApi.js';
import { useCarrier } from '../composables/useCarrier';
import { useLocale } from '../composables/useLocale';
import { mapStore } from '../store/mapStore.js';
import { toggleCarrier } from '../store/carrierStore.js';
import '../styles/place-detail.css';

type Place = Record<string, any>;
type Field = { label: string; value: string };
const props = defineProps<{ id: string }>();
const { t, locale } = useLocale();
const carrier = useCarrier();
const place = ref<Place | null>(null);
const loading = ref(true);
const errorMessage = ref('');
const introFields = ref<Field[]>([]);
const introError = ref(false);
const infoFields = ref<Field[]>([]);
const petFields = ref<Field[]>([]);
const images = ref<Array<{ url: string; thumbnail: string }>>([]);
const activeImage = ref('');
const weather = ref<any>(null);
const weatherError = ref('');
const mapElement = ref<HTMLElement | null>(null);
const mapError = ref('');
let alive = true;

const backHref = computed(() => {
  const keyword = mapStore.getState().lastKeyword;
  return keyword ? `#/map?keyword=${encodeURIComponent(keyword)}` : '#/map';
});
const carried = computed(() => (place.value ? carrier.contains(place.value.id) : false));
const telHref = computed(() =>
  place.value?.tel ? `tel:${place.value.tel.replace(/[^\d+-]/g, '')}` : '',
);
const directionHref = computed(() =>
  place.value && hasPosition(place.value)
    ? `https://map.kakao.com/link/to/${encodeURIComponent(place.value.title)},${place.value.lat},${place.value.lng}`
    : '',
);
const weatherMeta: Record<string, [string, string]> = {
  clear: ['☀️', '맑음'],
  cloudy: ['⛅', '구름 조금'],
  overcast: ['☁️', '흐림'],
  fog: ['🌫️', '안개'],
  rain: ['🌧️', '비'],
  snow: ['❄️', '눈'],
};
const observedAt = computed(() =>
  weather.value
    ? new Intl.DateTimeFormat(locale.value === 'en' ? 'en-US' : 'ko-KR', {
        timeZone: weather.value.timezone,
        hour: '2-digit',
        minute: '2-digit',
      }).format(weather.value.observedAt)
    : '',
);

const loadMap = async () => {
  if (!place.value || !mapElement.value) return;
  if (!hasPosition(place.value)) {
    mapError.value = t('위치 정보가 없어요.');
    return;
  }
  if (!hasKakaoKey()) {
    mapError.value = t('카카오맵 키(VITE_KAKAO_MAP_KEY)가 없어 지도를 표시할 수 없어요.');
    return;
  }
  try {
    const kakao = await loadKakaoMap();
    if (!alive || !mapElement.value) return;
    const position = new kakao.maps.LatLng(place.value.lat, place.value.lng);
    const map = new kakao.maps.Map(mapElement.value, { center: position, level: 4 });
    new kakao.maps.Marker({ position, map });
    keepMapFitted(map, mapElement.value);
  } catch (error) {
    mapError.value = error instanceof Error ? error.message : '지도를 불러오지 못했습니다.';
  }
};

onMounted(async () => {
  try {
    const loaded = (await getPlaceDetail(props.id)) as Place;
    place.value = loaded;
    activeImage.value = loaded.image || '';
    await nextTick();
    void loadMap();
    const p = loaded;
    await Promise.allSettled([
      getPlaceIntro(p.id, p.contentTypeId)
        .then((result: any) => {
          if (alive) introFields.value = result.fields;
        })
        .catch(() => {
          introError.value = true;
        }),
      getPlaceInfo(p.id, p.contentTypeId).then((items: any[]) => {
        if (alive)
          infoFields.value = items.map((item) => ({ label: item.title, value: item.text }));
      }),
      getPetInfo(p.id).then((fields: Field[]) => {
        if (alive) petFields.value = fields;
      }),
      getPlaceImages(p.id).then((items: any[]) => {
        if (!alive) return;
        const all = p.image
          ? [
              { url: p.image, thumbnail: p.thumbnail || p.image },
              ...items.filter((i) => i.url !== p.image),
            ]
          : items;
        images.value = all;
        if (!activeImage.value && all[0]) activeImage.value = all[0].url;
      }),
      hasPosition(p)
        ? getCurrentWeather({ latitude: p.lat, longitude: p.lng })
            .then((result: any) => {
              if (alive) weather.value = result;
            })
            .catch((error: Error) => {
              weatherError.value = error.message;
            })
        : Promise.resolve(),
    ]);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '관광지를 불러오지 못했습니다.';
  } finally {
    loading.value = false;
  }
});
onBeforeUnmount(() => {
  alive = false;
});
</script>

<template>
  <p v-if="loading" class="card muted" role="status">{{ t('불러오는 중...') }}</p>
  <section v-else-if="errorMessage" class="card">
    <a :href="backHref">&larr; {{ t('지도로 돌아가기') }}</a>
    <p class="error">{{ errorMessage }}</p>
  </section>
  <article v-else-if="place" class="place-detail">
    <a class="place-detail__back" :href="backHref">&larr; {{ t('지도로 돌아가기') }}</a>
    <header class="place-detail__hero">
      <div class="place-gallery">
        <div class="place-gallery__main">
          <img v-if="activeImage" :src="activeImage" :alt="place.title" />
          <div v-else class="place-gallery__fallback">{{ place.title.charAt(0) }}</div>
        </div>
        <div v-if="images.length > 1" class="place-gallery__thumbs">
          <button
            v-for="(image, index) in images"
            :key="image.url"
            type="button"
            :class="{ 'is-active': activeImage === image.url }"
            :aria-label="t('사진 {n}', { n: index + 1 })"
            @click="activeImage = image.url"
          >
            <img :src="image.thumbnail" alt="" loading="lazy" />
          </button>
        </div>
      </div>
      <div class="place-detail__heading">
        <div class="place-detail__chips">
          <span class="chip">{{ place.typeName }}</span
          ><span v-if="IS_TOUR_MOCK" class="chip chip--muted">{{ t('목업 데이터') }}</span>
        </div>
        <h1>{{ place.title }}</h1>
        <p v-if="place.address" class="place-detail__address">{{ place.address }}</p>
        <div class="place-detail__links">
          <button
            type="button"
            class="btn place-detail__carry"
            :class="{ 'is-carried': carried }"
            :aria-pressed="carried"
            @click="toggleCarrier(place)"
          >
            {{ t(carried ? '보따리에서 빼기' : '보따리에 담기') }}</button
          ><a v-if="telHref" class="btn" :href="telHref">{{
            t('전화 {tel}', { tel: place.tel })
          }}</a
          ><a
            v-if="place.homepage"
            class="btn"
            :href="place.homepage"
            target="_blank"
            rel="noopener noreferrer"
            >{{ t('홈페이지') }}</a
          ><a
            v-if="directionHref"
            class="btn"
            :href="directionHref"
            target="_blank"
            rel="noopener noreferrer"
            >{{ t('카카오맵 길찾기') }}</a
          >
        </div>
        <section class="weather-card">
          <div class="weather-card__head">
            <h2>{{ t('지금 날씨') }}</h2>
            <span v-if="weather" class="muted"
              >{{ t('{time} 기준 · Open-Meteo', { time: observedAt })
              }}{{ weather.isMock ? t(' (목업)') : '' }}</span
            >
          </div>
          <div v-if="weather" class="weather-card__now">
            <span class="weather-card__icon" aria-hidden="true">{{
              (weatherMeta[weather.kind] || weatherMeta.clear)[0]
            }}</span
            ><strong>{{ Math.round(weather.temperature) }}°</strong
            ><span>{{ t((weatherMeta[weather.kind] || weatherMeta.clear)[1]) }}</span>
          </div>
          <dl v-if="weather" class="weather-card__facts">
            <div>
              <dt>{{ t('강수량') }}</dt>
              <dd>{{ weather.precipitation ?? '-' }}mm</dd>
            </div>
            <div>
              <dt>{{ t('구름') }}</dt>
              <dd>{{ weather.cloudCover ?? '-' }}%</dd>
            </div>
          </dl>
          <p v-else class="muted">
            {{
              hasPosition(place)
                ? weatherError || t('불러오는 중...')
                : t('위치 정보가 없어 날씨를 불러올 수 없어요.')
            }}
          </p>
        </section>
      </div>
    </header>
    <div class="place-detail__grid">
      <section v-if="place.overview" class="card place-detail__wide">
        <h2>{{ t('소개') }}</h2>
        <p class="place-detail__text">{{ place.overview }}</p>
      </section>
      <section class="card">
        <h2>{{ t('이용 안내') }}</h2>
        <dl v-if="introFields.length" class="field-list">
          <div v-for="field in introFields" :key="field.label">
            <dt>{{ field.label }}</dt>
            <dd>{{ field.value }}</dd>
          </div>
        </dl>
        <p v-else class="muted">
          {{ introError ? t('이용 안내를 불러오지 못했어요.') : t('등록된 이용 안내가 없어요.') }}
        </p>
      </section>
      <section v-if="infoFields.length" class="card">
        <h2>{{ place.contentTypeId === '32' ? t('객실 정보') : t('추가 정보') }}</h2>
        <dl class="field-list">
          <div v-for="field in infoFields" :key="field.label">
            <dt>{{ field.label }}</dt>
            <dd>{{ field.value }}</dd>
          </div>
        </dl>
      </section>
      <section v-if="petFields.length" class="card">
        <h2>{{ t('반려동물 동반 여행') }}</h2>
        <dl class="field-list">
          <div v-for="field in petFields" :key="field.label">
            <dt>{{ field.label }}</dt>
            <dd>{{ field.value }}</dd>
          </div>
        </dl>
      </section>
      <section class="card place-detail__wide">
        <h2>{{ t('위치') }}</h2>
        <p v-if="place.address" class="muted">{{ place.address }}</p>
        <p v-if="mapError" class="muted">{{ mapError }}</p>
        <div ref="mapElement" class="place-detail__map" />
      </section>
    </div>
  </article>
</template>

<style scoped>
.place-detail__text,
.field-list dd {
  white-space: pre-line;
}
</style>
