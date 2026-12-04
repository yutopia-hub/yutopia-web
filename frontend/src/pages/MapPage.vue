<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import { hasKakaoKey, keepMapFitted, loadKakaoMap } from '../api/kakaoMap.js';
import { getPlaceIntro, hasPosition, IS_TOUR_MOCK, searchPlaces } from '../api/tourApi.js';
import { yutoChatApi } from '../api/yutoChatApi.js';
import { createYutoChatSession } from '../api/yutoChatSession.js';
import AiCourseModal from '../components/AiCourseModal.vue';
import CarrierWidget from '../components/CarrierWidget.vue';
import CourseDetails from '../components/CourseDetails.vue';
import YutoChatWidget from '../components/YutoChatWidget.vue';
import type { CarrierPlace } from '../composables/useCarrier';
import { useCarrier } from '../composables/useCarrier';
import { useLocale } from '../composables/useLocale';
import { addManyToCarrier, toggleCarrier } from '../store/carrierStore.js';
import { mapStore } from '../store/mapStore.js';
import { getItem } from '../utils/storage.js';
import '../styles/map.css';

type Place = Record<string, any>;
type Course = Record<string, any>;
const props = defineProps<{ keyword?: string }>();
const { t } = useLocale();
const carrier = useCarrier();
const mapElement = ref<HTMLElement | null>(null);
const sheetOpen = ref(Boolean(props.keyword));
const panel = ref<'search' | 'summary' | 'course'>('search');
const keyword = ref(props.keyword ?? '');
const places = ref<Place[]>([]);
const selected = ref<Place | null>(null);
const intro = ref<any>(null);
const status = ref(t('관광지를 검색하면 지도에 사진 핀으로 표시돼요.'));
const statusError = ref(false);
const mapError = ref('');
const searching = ref(false);
const aiOpen = ref(false);
const course = ref<Course | null>(null);
const courseMessage = ref('');
const yutoSession = ref<any>(null);
let kakao: any = null;
let map: any = null;
let searchId = 0;
let alive = true;
const pins = new Map<string, { overlay: any; element: HTMLElement }>();
let courseOverlays: any[] = [];

const selectedCarried = computed(() =>
  selected.value ? carrier.contains(selected.value.id) : false,
);
const handleLabel = computed(() =>
  sheetOpen.value
    ? t('접기')
    : course.value
      ? `✨ ${course.value.title}`
      : selected.value?.title || t('관광지 검색'),
);

const clearPins = () => {
  pins.forEach(({ overlay }) => overlay.setMap(null));
  pins.clear();
};
const clearCourseOverlays = () => {
  courseOverlays.forEach((overlay) => overlay.setMap(null));
  courseOverlays = [];
};
const fitPlaces = (items: Place[]) => {
  if (!map || !items.length) return;
  const bounds = new kakao.maps.LatLngBounds();
  items.forEach((item) => bounds.extend(new kakao.maps.LatLng(item.lat, item.lng)));
  if (items.length === 1) {
    map.setLevel(5);
    map.setCenter(new kakao.maps.LatLng(items[0].lat, items[0].lng));
  } else map.setBounds(bounds, 60, 40, sheetOpen.value ? 280 : 60, 40);
};
const selectPlace = async (place: Place) => {
  selected.value = place;
  intro.value = null;
  panel.value = 'summary';
  sheetOpen.value = true;
  pins.forEach(({ overlay, element }, id) => {
    const active = id === place.id;
    element.classList.toggle('is-selected', active);
    overlay.setZIndex(active ? 5 : 1);
  });
  if (map && hasPosition(place)) map.panTo(new kakao.maps.LatLng(place.lat, place.lng));
  try {
    intro.value = await getPlaceIntro(place.id, place.contentTypeId);
  } catch {
    intro.value = { error: true };
  }
};
const renderPins = () => {
  clearPins();
  if (!map || course.value) return;
  const located = places.value.filter(hasPosition);
  located.forEach((place) => {
    const pin = document.createElement('button');
    pin.type = 'button';
    pin.className = carrier.contains(place.id) ? 'place-pin is-carried' : 'place-pin';
    pin.setAttribute('aria-label', place.title);
    const label = document.createElement('span');
    label.className = 'place-pin__label';
    label.textContent = place.title;
    const thumb = document.createElement('span');
    thumb.className = 'place-pin__thumb';
    if (place.thumbnail) {
      const image = document.createElement('img');
      image.src = place.thumbnail;
      image.alt = '';
      image.onerror = () => {
        image.remove();
        thumb.textContent = place.title.charAt(0);
        thumb.classList.add('is-fallback');
      };
      thumb.append(image);
    } else {
      thumb.textContent = place.title.charAt(0);
      thumb.classList.add('is-fallback');
    }
    pin.append(label, thumb);
    pin.addEventListener('click', () => void selectPlace(place));
    const overlay = new kakao.maps.CustomOverlay({
      position: new kakao.maps.LatLng(place.lat, place.lng),
      content: pin,
      xAnchor: 0.5,
      yAnchor: 1,
      clickable: true,
    });
    overlay.setMap(map);
    pins.set(place.id, { overlay, element: pin });
  });
  fitPlaces(located);
};
const runSearch = async (value = keyword.value, silent = false) => {
  const term = value.trim();
  if (!term) return;
  const id = ++searchId;
  searching.value = true;
  statusError.value = false;
  status.value = silent ? t('주변 관광지를 불러오는 중...') : t('검색 중...');
  if (!silent) {
    keyword.value = term;
    mapStore.setState({ lastKeyword: term });
    history.replaceState(null, '', `#/map?keyword=${encodeURIComponent(term)}`);
    sheetOpen.value = true;
  }
  clearCourse();
  selected.value = null;
  panel.value = 'search';
  try {
    const result = await searchPlaces(term);
    if (!alive || id !== searchId) return;
    places.value = result;
    renderPins();
    status.value = silent
      ? result.length
        ? t('추천 관광지 {count}곳을 보여드려요. 원하는 곳을 검색해 보세요.', {
            count: result.length,
          })
        : t('관광지를 검색하면 지도에 사진 핀으로 표시돼요.')
      : result.length
        ? t("'{keyword}' 검색 결과 {count}곳", { keyword: term, count: result.length })
        : t("'{keyword}'에 대한 검색 결과가 없어요.", { keyword: term });
  } catch (error) {
    if (id === searchId) {
      status.value = error instanceof Error ? error.message : '검색하지 못했습니다.';
      statusError.value = true;
    }
  } finally {
    if (id === searchId) searching.value = false;
  }
};

const focusCarrier = (item: CarrierPlace) => {
  let place = places.value.find((p) => p.id === item.id);
  if (!place) {
    place = item;
    places.value = [...places.value, place];
    renderPins();
  }
  void selectPlace(place);
};
const drawCourse = () => {
  clearCourseOverlays();
  clearPins();
  if (!map || !course.value) return;
  const current = course.value;
  current.legs.forEach((leg: any) => {
    const a = current.stops[leg.from],
      b = current.stops[leg.to];
    const coords = leg.path?.length
      ? [[a.lat, a.lng], ...leg.path, [b.lat, b.lng]]
      : [
          [a.lat, a.lng],
          [b.lat, b.lng],
        ];
    const path = coords.map(([lat, lng]: [number, number]) => new kakao.maps.LatLng(lat, lng));
    const line = new kakao.maps.Polyline({
      path,
      strokeWeight: 6,
      strokeColor: '#3b5bdb',
      strokeOpacity: 0.9,
      strokeStyle: current.hasRoadPath ? 'solid' : 'shortdash',
    });
    line.setMap(map);
    courseOverlays.push(line);
  });
  current.stops.forEach((stop: any, index: number) => {
    const pin = document.createElement('button');
    pin.type = 'button';
    pin.className = `course-pin${index === current.stops.length - 1 ? ' is-last' : ''}`;
    pin.textContent = String(index + 1);
    pin.setAttribute('aria-label', `${index + 1}. ${stop.title}`);
    const name = document.createElement('span');
    name.className = 'course-pin__name';
    name.textContent = stop.title;
    pin.append(name);
    pin.onclick = () => {
      sheetOpen.value = true;
    };
    const overlay = new kakao.maps.CustomOverlay({
      position: new kakao.maps.LatLng(stop.lat, stop.lng),
      content: pin,
      yAnchor: 0.5,
      zIndex: 4,
      clickable: true,
    });
    overlay.setMap(map);
    courseOverlays.push(overlay);
  });
  fitPlaces(current.stops);
};
const showCourse = (value: Course) => {
  yutoSession.value?.dispose({ deleteConversation: true });
  course.value = value;
  panel.value = 'course';
  sheetOpen.value = false;
  aiOpen.value = false;
  yutoSession.value = createYutoChatSession(value, {
    api: yutoChatApi,
    getIdentity: () => ({ user: getItem('user'), token: getItem('token') }),
  });
  drawCourse();
};
function clearCourse() {
  if (!course.value) return;
  yutoSession.value?.dispose({ deleteConversation: true });
  yutoSession.value = null;
  course.value = null;
  courseMessage.value = '';
  clearCourseOverlays();
  panel.value = 'search';
  renderPins();
}
const carryCourse = (value: Course) => {
  if (
    !window.confirm(
      t('{title}의 장소 {count}곳을 보따리에 한 번에 담을까요?', {
        title: value.title,
        count: value.stops.length,
      }),
    )
  )
    return;
  const added = addManyToCarrier(value.stops);
  courseMessage.value = added
    ? t('{count}곳을 보따리에 담았어요.', { count: added })
    : t('이미 모두 보따리에 있어요.');
};
const goDetail = () => {
  if (selected.value)
    window.location.hash = `/map/details/${encodeURIComponent(selected.value.id)}`;
};

let pointerY: number | null = null;
const pointerDown = (event: PointerEvent) => {
  pointerY = event.clientY;
};
const pointerUp = (event: PointerEvent) => {
  if (pointerY === null) return;
  const delta = event.clientY - pointerY;
  pointerY = null;
  sheetOpen.value = Math.abs(delta) > 30 ? delta < 0 : !sheetOpen.value;
};

watch(carrier.items, () => {
  pins.forEach(({ element }, id) => element.classList.toggle('is-carried', carrier.contains(id)));
});

onMounted(async () => {
  if (hasKakaoKey()) {
    try {
      kakao = await loadKakaoMap();
      if (!alive || !mapElement.value) return;
      map = new kakao.maps.Map(mapElement.value, {
        center: new kakao.maps.LatLng(37.5663, 126.9779),
        level: 7,
      });
      keepMapFitted(map, mapElement.value);
    } catch (error) {
      mapError.value = error instanceof Error ? error.message : '지도를 불러오지 못했습니다.';
    }
  }
  const returnCourse = mapStore.getState().yutoReturnCourse;
  if (returnCourse && !props.keyword) {
    mapStore.setState({ yutoReturnCourse: null });
    showCourse(returnCourse);
  } else void runSearch(props.keyword || '서울', !props.keyword);
});
onBeforeUnmount(() => {
  alive = false;
  clearPins();
  clearCourseOverlays();
  yutoSession.value?.dispose({ deleteConversation: true });
});
</script>

<template>
  <section class="map-page" :class="{ 'is-sheet-open': sheetOpen }">
    <div ref="mapElement" class="map-canvas">
      <p v-if="!hasKakaoKey() || mapError" class="map-canvas__notice">
        {{ mapError || t('카카오맵 키(VITE_KAKAO_MAP_KEY)가 없어 지도를 표시할 수 없어요.')
        }}<br />{{ t('아래 검색과 상세정보는 그대로 사용할 수 있어요.') }}
      </p>
    </div>
    <div class="map-sheet" :class="{ 'is-open': sheetOpen }" :data-view="panel">
      <button
        type="button"
        class="map-sheet__handle"
        :aria-expanded="sheetOpen"
        aria-controls="map-sheet-body"
        @pointerdown="pointerDown"
        @pointerup="pointerUp"
      >
        <span class="map-sheet__grip" aria-hidden="true" /><span class="map-sheet__handle-label">{{
          handleLabel
        }}</span>
      </button>
      <div id="map-sheet-body" class="map-sheet__body">
        <div class="map-sheet__search">
          <form class="map-search-form" @submit.prevent="runSearch()">
            <input
              v-model="keyword"
              type="search"
              :placeholder="t('관광지 이름이나 지역 (예: 경복궁, 부산)')"
              autocomplete="off"
              required
            /><button type="submit" class="btn btn-primary" :disabled="searching">
              {{ t('검색') }}
            </button>
          </form>
          <div v-if="IS_TOUR_MOCK" class="map-sheet__chips">
            <span class="chip chip--muted">{{ t('목업 데이터로 동작 중') }}</span>
          </div>
          <p class="map-sheet__status" :class="statusError ? 'error' : 'muted'" role="status">
            {{ status }}
          </p>
          <ul class="map-results">
            <li v-for="place in places" :key="place.id">
              <button type="button" class="map-result" @click="selectPlace(place)">
                <span class="map-result__thumb" :class="{ 'is-fallback': !place.thumbnail }"
                  ><img
                    v-if="place.thumbnail"
                    :src="place.thumbnail"
                    alt=""
                    loading="lazy"
                  /><template v-else>{{ place.title.charAt(0) }}</template></span
                ><span class="map-result__text"
                  ><strong>{{ place.title }}</strong
                  ><span class="muted"
                    >{{ place.typeName }} · {{ place.address || t('주소 정보 없음') }}</span
                  ></span
                >
              </button>
            </li>
          </ul>
        </div>
        <article v-if="selected" class="place-summary">
          <button
            type="button"
            class="place-summary__back"
            @click="
              panel = 'search';
              selected = null;
            "
          >
            &larr; {{ t('검색 결과') }}
          </button>
          <div class="place-summary__main">
            <img
              v-if="selected.image"
              class="place-summary__image"
              :src="selected.image"
              :alt="selected.title"
            />
            <div v-else class="place-summary__image is-fallback">
              {{ selected.title.charAt(0) }}
            </div>
            <div class="place-summary__info">
              <span class="chip">{{ selected.typeName }}</span>
              <h3>{{ selected.title }}</h3>
              <dl class="place-summary__facts">
                <div v-if="selected.address">
                  <dt>{{ t('주소') }}</dt>
                  <dd>{{ selected.address }}</dd>
                </div>
                <div>
                  <dt>{{ t('운영 정보') }}</dt>
                  <dd>
                    {{
                      intro
                        ? intro.error
                          ? t('불러오지 못했어요.')
                          : intro.summary?.time || '-'
                        : t('불러오는 중...')
                    }}
                  </dd>
                </div>
                <div v-if="selected.tel">
                  <dt>{{ t('문의') }}</dt>
                  <dd>{{ selected.tel }}</dd>
                </div>
              </dl>
            </div>
          </div>
          <div class="place-summary__actions">
            <button
              type="button"
              class="btn"
              :class="{ 'is-carried': selectedCarried }"
              @click="toggleCarrier(selected)"
            >
              {{ t(selectedCarried ? '보따리에서 빼기' : '보따리에 담기') }}</button
            ><button type="button" class="btn btn-primary" @click="goDetail">
              {{ t('상세정보 보기') }}
            </button>
          </div>
        </article>
        <section v-if="course" class="map-course">
          <div class="map-course__head">
            <div>
              <span class="chip" :class="{ 'chip--muted': !course.aiUsed }">{{
                course.aiUsed ? t('AI 추천') : t('기본 추천')
              }}</span>
              <h3>{{ course.title }}</h3>
            </div>
            <button
              type="button"
              class="btn"
              @click="
                sheetOpen = false;
                drawCourse();
              "
            >
              🗺️ {{ t('전체 보기') }}
            </button>
          </div>
          <CourseDetails :course="course as any" />
          <p v-if="courseMessage" class="muted" role="status">{{ courseMessage }}</p>
          <div class="map-course__actions">
            <button type="button" class="btn" @click="clearCourse">{{ t('코스 닫기') }}</button
            ><button type="button" class="btn btn-primary" @click="carryCourse(course)">
              {{ t('보따리에 담기') }}
            </button>
          </div>
        </section>
      </div>
    </div>
    <CarrierWidget @locate="focusCarrier" @ai-course="aiOpen = true" />
    <AiCourseModal
      :open="aiOpen"
      @close="aiOpen = false"
      @show-map="showCourse"
      @carry="carryCourse"
    />
    <YutoChatWidget
      v-if="course && yutoSession"
      :key="course.title"
      :session="yutoSession"
      @login="mapStore.setState({ yutoReturnCourse: course })"
    />
  </section>
</template>
