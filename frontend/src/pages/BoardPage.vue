<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import { recommendPlaces } from '../algorithm/recommendation/recommendationEngine.js';
import { normalizeCandidates } from '../algorithm/recommendation/normalizePlaces.js';
import { getBoard, saveBoard } from '../api/boardApi.js';
import { getRecommendationCatalog } from '../api/recommendationApi.js';
import { getRecommendationWeather } from '../api/recommendationWeatherApi.js';
import { getCurrentWeather } from '../api/weatherApi.js';
import { toBoardPlace } from '../api/favoriteApi.js';
import CarrierIcon from '../components/CarrierIcon.vue';
import { useLocale } from '../composables/useLocale';
import { carrierStore } from '../store/carrierStore.js';
import { EV, FIX, N, pts, slots } from './board/config.js';
import { loadPlaces, normalizePlaces } from './board/data.js';
import { getVisiblePlaces } from './board/placeList.js';
import { createBoardState } from './board/state.js';
import { rollYut } from './board/yut-result.js';
import '../styles/board.css';
import '../styles/board-environment.css';
import '../styles/board-recommendation.css';

const props = withDefaults(defineProps<{ id?: string }>(), { id: 'default' });
const { t } = useLocale();
const board = createBoardState();
const special = FIX as Record<number, string>;
const state = ref<any>({ ...board.get() });
const collapsed = ref(false);
const toast = ref('');
const rollFaces = ref<boolean[]>([]);
const eventCard = ref<{ e: string; t: string; d: string; a: string } | null>(null);
const eventModal = ref<HTMLElement | null>(null);
const recommendationController = ref<AbortController | null>(null);
const weatherController = ref<AbortController | null>(null);
const now = ref(new Date());
let toastTimer: ReturnType<typeof setTimeout> | undefined;
let clockTimer: ReturnType<typeof setInterval> | undefined;
let weatherTimer: ReturnType<typeof setInterval> | undefined;
let unsubscribeState: (() => void) | undefined;
let unsubscribeCarrier: (() => void) | undefined;
let resolveFlight: ((index: number | null) => void) | undefined;
let alive = true;

const visiblePlaces = computed(() => getVisiblePlaces(state.value));
const count = computed(() => Object.keys(state.value.filled).length);
const progress = computed(() => `${(count.value / slots.length) * 100}%`);
const placeAt = (index: number) =>
  state.value.places.find((place: any) => place.id === state.value.filled[index]);
const diamond = (x: number, y: number, width: number, height: number) =>
  `${x},${y - height / 2} ${x + width / 2},${y} ${x},${y + height / 2} ${x - width / 2},${y}`;
const weatherMeta: Record<string, [string, string]> = {
  clear: ['☀️', '맑음'],
  cloudy: ['🌤️', '구름 많음'],
  overcast: ['☁️', '흐림'],
  fog: ['🌫️', '안개'],
  rain: ['🌧️', '비'],
  snow: ['🌨️', '눈'],
};
const weatherDisplay = computed(
  () => weatherMeta[state.value.environment.weather?.kind] ?? ['◌', '날씨 확인 중'],
);
const clock = computed(() =>
  new Intl.DateTimeFormat('ko-KR', {
    timeZone: state.value.environment.weather?.timezone,
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(now.value),
);

const notify = (message: string) => {
  toast.value = message;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (toast.value = ''), 2400);
};
const placeSelected = (place: any) => board.select(place.id);
const put = (index: number, id = state.value.selected) => {
  if (id && board.put(index, id)) notify(`${placeAt(index)?.n ?? ''} 배치 완료`);
};
const autoPut = (place: any) => {
  const index = slots.find((i) => !state.value.filled[i]);
  if (index !== undefined) put(index, place.id);
};
const drop = (event: DragEvent, index: number) => {
  const id = event.dataTransfer?.getData('text/plain');
  if (id) put(index, id);
};

const handleSlotClick = (index: number) => {
  if (state.value.destinations.includes(index) && resolveFlight) {
    const resolve = resolveFlight;
    resolveFlight = undefined;
    resolve(index);
    return;
  }
  if (!special[index]) put(index);
};
const handleSlotKeydown = (event: KeyboardEvent, index: number) => {
  if (event.key !== 'Enter' && event.key !== ' ') return;
  event.preventDefault();
  handleSlotClick(index);
};

const fly = async () => {
  const destinations = slots.filter(
    (index) => index !== state.value.position && state.value.filled[index],
  );
  if (!destinations.length) return;
  board.destinations(destinations);
  notify('✈️ 이동할 여행지를 선택하세요.');
  const destination = await new Promise<number | null>((resolve) => {
    resolveFlight = resolve;
  });
  board.destinations([]);
  if (destination === null || !alive) return;
  board.move(destination);
  notify(`✈️ ${placeAt(destination)?.n ?? '여행지'}(으)로 이동!`);
};

const showEvent = async (event: { e: string; t: string; d: string; a: string }) => {
  eventCard.value = event;
  await nextTick();
  eventModal.value?.focus();
  await new Promise((resolve) => setTimeout(resolve, 2000));
  eventCard.value = null;
};

const land = async () => {
  const position = state.value.position;
  if (special[position] === 'plane') {
    await fly();
    return;
  }
  if (special[position] === 'key') {
    const event = EV[Math.floor(Math.random() * EV.length)];
    await showEvent(event);
    if (!alive) return;
    if (event.a === 'next') {
      let next = position;
      do next = (next + 1) % N;
      while (special[next]);
      board.move(next);
    } else if (event.a === 'plane') {
      while (state.value.position !== 6) {
        board.move((state.value.position + 1) % N);
        await new Promise((resolve) => setTimeout(resolve, 260));
      }
      await fly();
    }
    return;
  }
  const place = placeAt(position);
  const rewarded = board.claimReward(position);
  if (rewarded)
    notify(
      place
        ? t('🎁 새 여행지 {name}에 도착! 보상 +1', { name: place.n })
        : t('🎁 다녀온 자리에 다시 왔어요! 보상 +1'),
    );
  else if (place) notify(t('{emoji} {name} 도착!', { emoji: place.e, name: place.n }));
  if (place) board.visit(position);
};
const roll = async () => {
  if (state.value.isBusy || !state.value.isReady) return;
  board.busy(true);
  board.start();
  const result = rollYut();
  rollFaces.value = result.flatFaces;
  board.result(`${result.name}! ${result.steps}칸 이동!`);
  await new Promise((resolve) => setTimeout(resolve, 900));
  for (let step = 0; step < result.steps; step++) {
    board.move((state.value.position + 1) % N);
    await new Promise((resolve) => setTimeout(resolve, 260));
  }
  await land();
  rollFaces.value = [];
  board.busy(false);
};
const save = async () => {
  try {
    await saveBoard(board.payload(props.id));
    notify(t('보드가 저장되었습니다'));
  } catch (error) {
    notify(error instanceof Error ? error.message : '저장하지 못했습니다.');
  }
};
const reset = () => {
  board.reset();
  notify(t('보드를 초기화했어요. 저장하면 초기화 상태가 유지됩니다.'));
};

const loadRecommendations = async () => {
  recommendationController.value?.abort();
  const controller = new AbortController();
  recommendationController.value = controller;
  board.source('recommended');
  board.recommendations({ places: [], status: 'loading' });
  try {
    const value: any = board.get();
    const carrier = carrierStore.getState().items;
    const placed = slots.flatMap((index) => {
      const found = value.places.find((p: any) => p.id === value.filled[index]);
      return found ? [found] : [];
    });
    const catalog = await getRecommendationCatalog({ signal: controller.signal });
    const candidates = normalizeCandidates([...catalog.places, ...carrier, ...placed]);
    const weather = await getRecommendationWeather(candidates, { signal: controller.signal });
    const result = (recommendPlaces as any)({
      carrier,
      board: placed,
      candidates: catalog.places,
      weatherById: weather.weatherById,
    });
    const originals = new Map(
      [...catalog.places, ...carrier, ...placed].map((p: any) => [String(p.id), p]),
    );
    const recommendations = normalizePlaces(
      result.recommendations.map((recommendation: any) => {
        const original: any = originals.get(recommendation.id);
        return { ...(original.n ? original : toBoardPlace(original)), recommendation };
      }),
    );
    board.recommendations({
      places: recommendations,
      status: 'loaded',
      note: '전국 여행지에서 골랐어요. 마음에 드는 곳을 한 곳씩 놓아보세요.',
    });
  } catch (error) {
    if (!controller.signal.aborted)
      board.recommendations({
        places: [],
        status: 'error',
        error: error instanceof Error ? error.message : '추천 여행지를 불러오지 못했어요.',
      });
  }
};
const changeSource = (source: string) => {
  if (source === 'recommended') void loadRecommendations();
  else {
    recommendationController.value?.abort();
    board.source('carrier');
  }
};

const refreshWeather = async (coordinates = { latitude: 37.5665, longitude: 126.978 }) => {
  weatherController.value?.abort();
  const controller = new AbortController();
  weatherController.value = controller;
  board.environment({ status: 'loading', note: '' });
  try {
    const weather = await getCurrentWeather(coordinates, { signal: controller.signal });
    if (alive) board.environment({ weather, status: 'loaded', note: '' });
  } catch {
    if (alive && !controller.signal.aborted)
      board.environment({ status: 'error', note: '날씨 연결 실패 · 다시 시도해 주세요' });
  }
};
const locate = () => {
  if (!navigator.geolocation) {
    board.environment({ note: '현재 위치를 지원하지 않아 서울 기준으로 표시합니다.' });
    return;
  }
  board.environment({ locating: true });
  navigator.geolocation.getCurrentPosition(
    (position) => {
      board.environment({ location: '현재 위치', locating: false });
      void refreshWeather({
        latitude: position.coords.latitude,
        longitude: position.coords.longitude,
      });
    },
    () =>
      board.environment({ locating: false, note: '위치를 확인할 수 없어 서울 기준을 유지합니다.' }),
    { timeout: 10000, maximumAge: 300000 },
  );
};

onMounted(async () => {
  unsubscribeState = board.subscribe(
    (value: any) =>
      (state.value = { ...value, filled: { ...value.filled }, visited: [...value.visited] }),
  );
  unsubscribeCarrier = carrierStore.subscribe(({ items }: any) =>
    board.load(normalizePlaces(items.map(toBoardPlace))),
  );
  try {
    const loaded = await loadPlaces();
    board.load(loaded);
    const saved = await getBoard(props.id);
    if (saved?.boardId === props.id)
      board.restore(saved.cells, normalizePlaces(saved.places ?? []));
  } catch (error) {
    board.fail(error instanceof Error ? error.message : '보따리를 불러오지 못했습니다.');
  }
  void refreshWeather();
  clockTimer = setInterval(() => (now.value = new Date()), 30000);
  weatherTimer = setInterval(() => void refreshWeather(), 15 * 60000);
});
onBeforeUnmount(() => {
  alive = false;
  resolveFlight?.(null);
  resolveFlight = undefined;
  unsubscribeState?.();
  unsubscribeCarrier?.();
  recommendationController.value?.abort();
  weatherController.value?.abort();
  clearTimeout(toastTimer);
  clearInterval(clockTimer);
  clearInterval(weatherTimer);
});
</script>

<template>
  <section
    class="travel-board"
    :data-weather="state.environment.weather?.kind || 'unavailable'"
    aria-label="나만의 여행 보드게임"
  >
    <div id="board-stage">
      <svg id="board-board" viewBox="0 0 1000 640" preserveAspectRatio="xMidYMid meet">
        <ellipse cx="500" cy="360" rx="458" ry="254" fill="#e3d6a4" />
        <ellipse cx="500" cy="340" rx="450" ry="245" fill="#fbfae9" />
        <ellipse cx="500" cy="340" rx="190" ry="80" fill="#b8e8f4" />
        <path
          :d="`M${pts.map((p) => `${p.x} ${p.y}`).join(' L')} Z`"
          fill="none"
          stroke="#eadfb8"
          stroke-width="34"
          stroke-linejoin="round"
        />
        <path
          :d="`M${pts.map((p) => `${p.x} ${p.y}`).join(' L')} Z`"
          fill="none"
          stroke="#fff"
          stroke-width="26"
          stroke-linejoin="round"
        />
        <g
          v-for="(point, index) in pts"
          :key="index"
          class="slot"
          :class="{
            pick: state.destinations.includes(index),
            visited: state.visited.includes(index) && !placeAt(index),
          }"
          :transform="`translate(${point.x} ${point.y})`"
          role="button"
          :tabindex="
            state.destinations.includes(index) || (!special[index] && !placeAt(index)) ? 0 : -1
          "
          @click="handleSlotClick(index)"
          @keydown="handleSlotKeydown($event, index)"
          @dragover.prevent
          @drop="drop($event, index)"
        >
          <polygon
            :points="
              diamond(
                0,
                special[index] ? 0 : 8,
                special[index] ? 150 : 112,
                special[index] ? 88 : 66,
              )
            "
            :fill="
              special[index] === 'key'
                ? '#ffd84a'
                : special[index] === 'plane'
                  ? '#d2f0fb'
                  : special[index] === 'start'
                    ? '#ffeaa3'
                    : '#fffdf6'
            "
            :stroke="special[index] ? '#b07f00' : '#e8d98a'"
            stroke-width="2"
          />
          <template v-if="special[index]">
            <text text-anchor="middle" y="7" font-size="30">
              {{ special[index] === 'start' ? '🧳' : special[index] === 'plane' ? '✈️' : '🗝️' }}
            </text>
            <text text-anchor="middle" y="42" font-size="12" font-weight="700">
              {{
                special[index] === 'start'
                  ? 'START'
                  : special[index] === 'plane'
                    ? '공항'
                    : '황금 열쇠'
              }}
            </text>
          </template>
          <template v-else-if="placeAt(index)">
            <text text-anchor="middle" y="0" font-size="30">{{ placeAt(index).e }}</text>
            <text text-anchor="middle" y="20" font-size="10" font-weight="700">
              {{ placeAt(index).n }}
            </text>
          </template>
          <text v-else text-anchor="middle" y="12" font-size="10" fill="#a89a5c">+ 여행지</text>
        </g>
        <g
          :transform="`translate(${pts[state.position].x} ${pts[state.position].y - 36})`"
          class="board-player"
        >
          <circle r="15" fill="#5fb7d4" stroke="#2b6b80" />
          <text text-anchor="middle" y="6" font-size="18">🧑‍✈️</text>
        </g>
      </svg>
    </div>
    <aside id="board-environment" aria-label="현재 시간과 날씨">
      <span id="board-weather-icon">{{ weatherDisplay[0] }}</span>
      <div class="environment-reading">
        <div>
          <time>{{ clock }}</time
          ><span
            >{{ weatherDisplay[1] }}
            {{
              state.environment.weather
                ? `${Math.round(state.environment.weather.temperature)}°`
                : ''
            }}</span
          >
        </div>
        <small
          >{{ state.environment.location }} ·
          {{ state.environment.note || '현재 날씨 기준' }}</small
        >
      </div>
      <div class="environment-actions">
        <button type="button" :disabled="state.environment.locating" @click="locate">
          {{ state.environment.locating ? '위치 확인 중…' : '현재 위치 사용' }}</button
        ><button
          type="button"
          :disabled="state.environment.status === 'loading'"
          aria-label="날씨 다시 불러오기"
          @click="refreshWeather()"
        >
          ↻
        </button>
      </div>
    </aside>
    <aside id="board-left" class="panel" :class="{ collapsed }">
      <div class="panel-head">
        <h2>{{ state.source === 'recommended' ? '추천 여행지' : t('내 여행 보따리') }}</h2>
        <button type="button" :aria-expanded="!collapsed" @click="collapsed = !collapsed">
          <CarrierIcon :size="34" />
        </button>
      </div>
      <div v-show="!collapsed" id="board-left-body">
        <div class="board-source-switch" role="group">
          <button
            type="button"
            :aria-pressed="state.source === 'carrier'"
            @click="changeSource('carrier')"
          >
            {{ t('내 여행 보따리') }}</button
          ><button
            type="button"
            :aria-pressed="state.source === 'recommended'"
            @click="changeSource('recommended')"
          >
            추천 여행지
          </button>
        </div>
        <p class="sub">{{ t('끌어다 놓거나 더블클릭해 빈 칸에 넣어보세요.') }}</p>
        <p v-if="state.recommendationNote" class="sub">{{ state.recommendationNote }}</p>
        <p
          v-if="state.source === 'recommended' && state.recommendationStatus === 'loading'"
          role="status"
        >
          추천 여행지를 찾고 있어요…
        </p>
        <p v-else-if="state.status === 'error'" class="error">{{ state.error }}</p>
        <div id="board-list">
          <button
            v-for="place in visiblePlaces"
            :key="place.id"
            type="button"
            class="card"
            :class="{
              used: Object.values(state.filled).includes(place.id),
              selected: state.selected === place.id,
            }"
            draggable="true"
            :disabled="state.isBusy"
            @click="placeSelected(place)"
            @dblclick="autoPut(place)"
            @dragstart="$event.dataTransfer?.setData('text/plain', place.id)"
          >
            <div class="im" :style="{ background: place.col }">{{ place.e }}</div>
            <div>
              <b>{{ place.n }}</b
              ><small>{{ place.r }}<br />{{ place.c }}</small>
            </div>
          </button>
        </div>
        <button
          v-if="state.recommendationStatus === 'error'"
          type="button"
          class="btn"
          @click="loadRecommendations"
        >
          추천 다시 불러오기
        </button>
        <p v-if="!visiblePlaces.length && state.source === 'carrier'">
          <a href="#/map">{{ t('여행지 탐색') }}</a>
        </p>
      </div>
    </aside>
    <aside id="board-info" class="panel">
      <h2>My Travel Board</h2>
      <div class="sub">{{ count }} / {{ slots.length }} 여행지 등록됨</div>
      <div id="board-stats">
        <span
          >🏅 {{ t('마일리지') }} <b>{{ state.mileage }}</b></span
        ><span
          >🎁 {{ t('보상') }} <b>{{ state.rewards }}</b></span
        >
      </div>
      <div class="bar"><i :style="{ width: progress }" /></div>
      <div class="row">
        <button class="btn pri" :disabled="state.status !== 'loaded' || state.isBusy" @click="save">
          {{ t('보드 저장') }}</button
        ><button class="btn" :disabled="state.isBusy" @click="reset">{{ t('보드 초기화') }}</button>
      </div>
    </aside>
    <aside id="board-yut" class="panel">
      <div id="board-res">{{ state.result }}</div>
      <button id="board-roll" :disabled="!state.isReady || state.isBusy" @click="roll">
        🪵 {{ t('윷 던지기') }}
      </button>
      <div class="sub">
        {{
          state.started
            ? t('다녀온 칸은 비워져요. 다시 오면 보상을 받아요!')
            : state.isReady
              ? t('준비됐어요! 윷을 던져 출발하세요.')
              : t('여행지 8곳을 모두 놓으면 시작할 수 있어요.')
        }}
      </div>
    </aside>
    <div v-if="rollFaces.length" id="board-thrown" class="vue-yut-thrown" aria-hidden="true">
      <div v-for="(flat, index) in rollFaces" :key="index" class="yut-stick" :data-flat="flat">
        {{ flat ? '▥' : '▯' }}
      </div>
    </div>
    <div id="board-toast" :class="{ show: toast }" role="status">{{ toast }}</div>
    <div
      v-if="eventCard"
      id="board-modal"
      ref="eventModal"
      class="on"
      role="dialog"
      aria-modal="true"
      aria-label="황금 열쇠 이벤트"
      tabindex="-1"
      @keydown.tab.prevent
    >
      <div class="flip">
        <div>
          <span class="e">{{ eventCard.e }}</span
          ><b>{{ eventCard.t }}</b
          ><span>{{ eventCard.d }}</span>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
#board-board {
  width: 100%;
  height: 100%;
}
.board-player {
  transition: transform 0.3s ease;
}
.vue-yut-thrown {
  opacity: 1;
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 1rem;
}
.vue-yut-thrown .yut-stick {
  font-size: 3rem;
  animation: vue-yut-toss 0.8s ease both;
}
@keyframes vue-yut-toss {
  from {
    transform: translateY(8rem) rotate(0);
    opacity: 0;
  }
  to {
    transform: translateY(0) rotate(720deg);
    opacity: 1;
  }
}
</style>
