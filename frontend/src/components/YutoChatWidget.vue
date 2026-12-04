<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import { authStore, logout } from '../store/authStore.js';
import { normalizeYutoEvidence } from '../utils/yutoEvidence.js';
import '../styles/yuto-chat.css';

type Session = Record<string, any>;
const props = withDefaults(defineProps<{ session: Session; placement?: string }>(), {
  placement: 'map',
});
const emit = defineEmits<{ login: [] }>();
const opened = ref(false);
const draft = ref('');
const confirmReset = ref(false);
const state = ref(props.session.getState());
const textarea = ref<HTMLTextAreaElement | null>(null);
const scrollArea = ref<HTMLElement | null>(null);
let unsubscribe: (() => void) | undefined;
let unsubscribeAuth: (() => void) | undefined;

const disabled = computed(
  () =>
    state.value.busy ||
    !state.value.available ||
    !state.value.loggedIn ||
    state.value.requiresLogin ||
    state.value.expired ||
    state.value.needsRefresh,
);
const suggestions = [
  ['첫 구간 도보 시간', '첫 번째 장소에서 두 번째 장소까지 걸어서 얼마나 걸려?'],
  ['가는 길 음식점', '첫 번째 장소에서 두 번째 장소로 가는 길에 음식점 있어?'],
  ['가는 길 경찰서', '첫 번째 장소에서 두 번째 장소로 가는 길에 경찰서나 지구대 있어?'],
];

const evidencePlaces = (evidence: any[] = []) => normalizeYutoEvidence(evidence).places;
const sync = async () => {
  state.value = props.session.getState();
  await nextTick();
  if (scrollArea.value) scrollArea.value.scrollTop = scrollArea.value.scrollHeight;
};
const focus = () => nextTick(() => textarea.value?.focus());

const toggle = async () => {
  opened.value = !opened.value;
  if (opened.value) {
    await props.session.open();
    await sync();
    focus();
  }
};
const send = async (value = draft.value) => {
  const message = value.trim();
  if (!message || message.length > 2000 || disabled.value) return;
  draft.value = '';
  const ok = await props.session.send(message);
  if (!ok && !draft.value) draft.value = message;
  await sync();
  focus();
};
const restart = async () => {
  confirmReset.value = false;
  if (await props.session.restart()) draft.value = '';
  await sync();
  focus();
};
const reconnect = async (refresh = false) => {
  await (refresh ? props.session.refresh() : props.session.open());
  await sync();
  focus();
};
const loginAgain = () => {
  emit('login');
  logout();
  window.location.hash = '/login';
};
const onKeydown = (event: KeyboardEvent) => {
  if (event.key === 'Escape' && opened.value) opened.value = false;
  else if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
    event.preventDefault();
    void send();
  }
};

onMounted(() => {
  unsubscribe = props.session.subscribe(sync);
  unsubscribeAuth = authStore.subscribe(() => {
    props.session.syncIdentity();
    void sync();
  });
  props.session.syncIdentity();
  void sync();
});
onBeforeUnmount(() => {
  unsubscribe?.();
  unsubscribeAuth?.();
});
</script>

<template>
  <aside class="yuto-widget" :class="{ 'is-open': opened }" :data-placement="placement">
    <section v-show="opened" class="yuto-panel" aria-labelledby="yuto-chat-title">
      <header class="yuto-panel__head">
        <span class="yuto-avatar"
          ><svg viewBox="0 0 40 40" fill="none" aria-hidden="true">
            <path
              d="M8 9h24a5 5 0 0 1 5 5v13a5 5 0 0 1-5 5H18l-8 5v-5H8a5 5 0 0 1-5-5V14a5 5 0 0 1 5-5Z"
              stroke="currentColor"
              stroke-width="2.5"
            />
            <circle cx="13" cy="18" r="2" fill="currentColor" />
            <circle cx="27" cy="18" r="2" fill="currentColor" /></svg
        ></span>
        <div>
          <h3 id="yuto-chat-title">유토</h3>
          <p>이 코스의 이동 도우미</p>
        </div>
        <button
          type="button"
          class="yuto-icon-button"
          aria-label="유토 대화 닫기"
          @click="opened = false"
        >
          &times;
        </button>
      </header>
      <details class="yuto-course">
        <summary>{{ state.course.title }}</summary>
        <ol>
          <li v-for="stop in state.course.stops" :key="stop.id">{{ stop.title }}</li>
        </ol>
      </details>
      <div ref="scrollArea" class="yuto-panel__scroll">
        <p class="yuto-welcome">
          안녕하세요, 유토예요. 이 코스의 이동 시간과 가는 길의 음식점·경찰서 등을 물어보세요.
        </p>
        <div v-if="!state.messages.length && !state.pendingMessage" class="yuto-suggestions">
          <button
            v-for="item in suggestions"
            :key="item[0]"
            type="button"
            :disabled="disabled"
            @click="send(item[1])"
          >
            {{ item[0] }}
          </button>
        </div>
        <ol class="yuto-messages" role="log" aria-live="polite">
          <template v-for="(turn, index) in state.messages" :key="index"
            ><li class="yuto-message yuto-message--user">
              <span class="sr-only">나: </span>
              <p>{{ turn.user }}</p>
            </li>
            <li class="yuto-message yuto-message--assistant">
              <strong>유토</strong>
              <p>{{ turn.assistant }}</p>
              <ul v-if="evidencePlaces(turn.evidence).length" class="yuto-places">
                <li v-for="place in evidencePlaces(turn.evidence)" :key="place.title">
                  <strong>{{ place.title }}</strong
                  ><span>{{ place.address }}</span
                  ><a
                    v-if="place.placeUrl"
                    :href="place.placeUrl"
                    target="_blank"
                    rel="noopener noreferrer"
                    >장소 정보 보기</a
                  >
                </li>
              </ul>
            </li></template
          >
          <template v-if="state.pendingMessage"
            ><li class="yuto-message yuto-message--user">
              <p>{{ state.pendingMessage }}</p>
            </li>
            <li class="yuto-message yuto-message--assistant" role="status">
              <strong>유토</strong>
              <p>코스 정보를 확인하고 있어요…</p>
            </li></template
          >
        </ol>
      </div>
      <div class="yuto-notice" role="status">
        <template v-if="!state.available">지금은 유토 대화에 연결할 수 없어요.</template
        ><button
          v-else-if="!state.loggedIn || state.requiresLogin"
          type="button"
          @click="loginAgain"
        >
          로그인하고 대화하기</button
        ><span v-else-if="state.phase === 'loading'">대화를 준비하고 있어요…</span
        ><button v-else-if="state.expired" type="button" @click="restart">새 대화 시작</button
        ><button v-else-if="state.needsRefresh" type="button" @click="reconnect(true)">
          답변 상태 확인</button
        ><button
          v-else-if="state.phase === 'error' && !state.conversationId"
          type="button"
          @click="reconnect(false)"
        >
          다시 연결
        </button>
      </div>
      <p v-if="state.error" class="yuto-error" role="alert">{{ state.error }}</p>
      <div v-if="confirmReset" class="yuto-reset">
        현재 대화를 지우고 새로 시작할까요?
        <button type="button" :disabled="state.busy" @click="restart">새로 시작</button
        ><button type="button" :disabled="state.busy" @click="confirmReset = false">취소</button>
      </div>
      <form class="yuto-form" @submit.prevent="send()">
        <label class="sr-only" for="yuto-message">유토에게 질문하기</label
        ><textarea
          id="yuto-message"
          ref="textarea"
          v-model="draft"
          rows="2"
          maxlength="2000"
          placeholder="예) 이 식당을 들르면 얼마나 더 걸려?"
          :disabled="disabled"
          required
          @keydown="onKeydown"
        />
        <div class="yuto-form__foot">
          <button
            type="button"
            :disabled="state.busy || !state.loggedIn"
            @click="confirmReset = true"
          >
            새 대화</button
          ><span class="yuto-counter">{{ draft.length }} / 2000</span
          ><button type="submit" class="btn btn-primary" :disabled="disabled">보내기</button>
        </div>
      </form>
    </section>
    <button
      type="button"
      class="yuto-launcher"
      :aria-expanded="opened"
      aria-label="유토와 이 코스 대화하기"
      @click="toggle"
    >
      <span>💬</span><span>유토</span>
    </button>
  </aside>
</template>
