<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue';

import { weatherProfile } from '../algorithm/weatherPolicy.js';
import { buildAiCourse } from '../api/aiCourse.js';
import { fetchCourseWeather } from '../api/courseWeather.js';
import { COURSE_CATEGORIES, geocodeRegion } from '../api/coursePlaces.js';
import { useLocale } from '../composables/useLocale';
import CourseDetails from './CourseDetails.vue';
import WeatherScene from './WeatherScene.vue';
import '../styles/ai-course.css';

type Course = Record<string, any>;
const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{ close: []; showMap: [course: Course]; carry: [course: Course] }>();
const { t } = useLocale();
const form = reactive({ region: '', categories: [] as string[] });
const phase = ref<'form' | 'loading' | 'result'>('form');
const errorMessage = ref('');
const weatherLoading = ref(false);
const loadedWeather = ref<{ weather: any; region: string; regionName: string } | null>(null);
const course = ref<Course | null>(null);
let requestId = 0;

const close = () => emit('close');
const onKeydown = (event: KeyboardEvent) => {
  if (props.open && event.key === 'Escape') close();
};
onMounted(() => window.addEventListener('keydown', onKeydown));
onBeforeUnmount(() => {
  requestId += 1;
  window.removeEventListener('keydown', onKeydown);
});

const loadWeather = async () => {
  const region = form.region.trim();
  if (!region) {
    errorMessage.value = t('지역을 먼저 입력해 주세요.');
    return;
  }
  weatherLoading.value = true;
  errorMessage.value = '';
  try {
    const center = await geocodeRegion(region);
    loadedWeather.value = {
      weather: await fetchCourseWeather(center),
      region,
      regionName: center.name || region,
    };
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '날씨를 불러오지 못했습니다.';
  } finally {
    weatherLoading.value = false;
  }
};

const submit = async () => {
  const region = form.region.trim();
  if (!region) {
    errorMessage.value = t('지역을 먼저 입력해 주세요.');
    return;
  }
  const id = ++requestId;
  phase.value = 'loading';
  errorMessage.value = '';
  try {
    const weather =
      loadedWeather.value?.region === region ? loadedWeather.value.weather : undefined;
    const result = await buildAiCourse(region, form.categories, { weather });
    if (id !== requestId) return;
    course.value = result;
    phase.value = 'result';
  } catch (error) {
    if (id !== requestId) return;
    errorMessage.value = error instanceof Error ? error.message : '코스를 만들지 못했습니다.';
    phase.value = 'form';
  }
};
const retry = () => {
  course.value = null;
  phase.value = 'form';
};
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="ai-modal-backdrop" @mousedown.self="close">
      <div
        class="ai-modal ai-modal--course"
        role="dialog"
        aria-modal="true"
        aria-labelledby="ai-course-title"
      >
        <div v-if="phase === 'loading'" class="ai-course__loading" role="status">
          <span class="ai-spinner" aria-hidden="true" /><strong>{{
            t('AI 가 코스를 짜는 중이에요...')
          }}</strong
          ><span class="muted">{{ t('주변 장소 찾기 → AI 선택 → 최단 경로(TSP) 계산') }}</span>
        </div>
        <template v-else-if="phase === 'form'">
          <header class="ai-modal__head">
            <h2 id="ai-course-title">✨ {{ t('AI 코스 추천') }}</h2>
            <button type="button" class="ai-modal__close" :aria-label="t('닫기')" @click="close">
              &times;
            </button>
          </header>
          <p class="muted">
            {{
              t(
                '가고 싶은 동네와 관심 있는 카테고리를 고르면 AI 가 코스를 짜고, 최단 경로로 순서를 정해 드려요.',
              )
            }}
          </p>
          <form class="ai-course__form" @submit.prevent="submit">
            <label class="ai-course__field"
              ><span>{{ t('지역 (구 / 동)') }}</span
              ><input
                v-model="form.region"
                required
                maxlength="40"
                autocomplete="off"
                :placeholder="t('예) 강남구 역삼동, 종로구, 성수동')"
            /></label>
            <div class="ai-weather">
              <button
                type="button"
                class="btn ai-weather__btn"
                :disabled="weatherLoading"
                @click="loadWeather"
              >
                {{
                  weatherLoading
                    ? `⏳ ${t('날씨 불러오는 중...')}`
                    : `🌤️ ${t('현재 날씨 불러오기')}`
                }}</button
              ><span class="muted ai-weather__hint">{{
                t('날씨에 맞춰 실내·야외 장소와 이동 수단을 골라요.')
              }}</span
              ><WeatherScene
                v-if="loadedWeather"
                :weather="loadedWeather.weather"
                :reason="weatherProfile(loadedWeather.weather).reason"
                :region-name="loadedWeather.regionName"
              />
            </div>
            <fieldset class="ai-course__field">
              <legend>{{ t('카테고리 (여러 개 선택)') }}</legend>
              <div class="ai-course__chips">
                <label v-for="category in COURSE_CATEGORIES" :key="category.key" class="ai-chip"
                  ><input v-model="form.categories" type="checkbox" :value="category.key" /><span
                    >{{ category.emoji }} {{ t(category.label) }}</span
                  ></label
                >
              </div>
            </fieldset>
            <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>
            <button type="submit" class="btn btn-primary ai-course__submit">
              {{ t('코스 추천받기') }}
            </button>
          </form>
        </template>
        <template v-else-if="course">
          <header class="ai-modal__head">
            <div>
              <span class="chip" :class="{ 'chip--muted': !course.aiUsed }">{{
                course.aiUsed ? t('AI 추천') : t('기본 추천')
              }}</span>
              <h2 id="ai-course-title">{{ course.title }}</h2>
            </div>
            <button type="button" class="ai-modal__close" :aria-label="t('닫기')" @click="close">
              &times;
            </button>
          </header>
          <p v-if="course.summary">{{ course.summary }}</p>
          <p v-if="!course.aiUsed" class="muted">
            {{ t('AI 를 사용할 수 없어 주변 인기 장소로 코스를 만들었어요.') }}
          </p>
          <CourseDetails :course="course as any" />
          <div class="ai-modal__actions">
            <button type="button" class="btn" @click="retry">{{ t('다시 추천') }}</button
            ><button type="button" class="btn" @click="emit('carry', course)">
              {{ t('보따리에 담기') }}</button
            ><button type="button" class="btn btn-primary" @click="emit('showMap', course)">
              {{ t('지도에서 코스 보기') }}
            </button>
          </div>
        </template>
      </div>
    </div>
  </Teleport>
</template>
