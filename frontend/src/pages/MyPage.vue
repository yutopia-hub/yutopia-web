<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';

import { getMyActivity } from '../api/myActivityApi.js';
import { deleteMyAccount, getMyProfile } from '../api/memberApi.js';
import { useLocale } from '../composables/useLocale';
import type { Member } from '../composables/useAuth';
import { isAuthenticated, logout, updateUser } from '../store/authStore.js';
import { formatDate } from '../utils/format.js';
import '../styles/member.css';

interface Activity {
  isMock: boolean;
  summary: { bagCount: number; completionCount: number; rewardCount: number };
  bag: Array<{ id?: string; name?: string; contentType?: string; region?: string }>;
  completions: Array<{ roundNumber?: number | string; places?: string[]; completedAt?: string }>;
  rewards: Array<{ id?: string; name?: string; status?: string; acquiredAt?: string }>;
}

const props = defineProps<{ section?: string }>();
const { t } = useLocale();
const user = ref<Member | null>(null);
const activity = ref<Activity | null>(null);
const loading = ref(true);
const errorMessage = ref('');
const deletePassword = ref('');
const deleteConfirmed = ref(false);
const deleting = ref(false);

const summaryCards = computed(() => {
  if (!activity.value) return [];
  return [
    {
      title: t('보따리'),
      count: activity.value.summary.bagCount,
      caption: t('저장한 여행지'),
      type: 'bag',
      unit: t('개'),
    },
    {
      title: t('완주'),
      count: activity.value.summary.completionCount,
      caption: t('윷판 한 바퀴 완주'),
      type: 'finish',
      unit: t('회'),
    },
    {
      title: t('보상'),
      count: activity.value.summary.rewardCount,
      caption: t('획득한 보상'),
      type: 'reward',
      unit: t('개'),
    },
  ];
});

const rewardState = (status?: string) => {
  const states: Record<string, { label: string; className: string }> = {
    available: { label: t('사용 가능'), className: 'available' },
    used: { label: t('사용 완료'), className: 'used' },
    expired: { label: t('기간 만료'), className: 'expired' },
  };
  return states[status ?? ''] ?? { label: t('상태 확인 중'), className: 'unknown' };
};

onMounted(async () => {
  if (!isAuthenticated()) {
    window.location.hash = '/login';
    return;
  }
  try {
    const profile = (await getMyProfile()) as Member;
    user.value = profile;
    updateUser(profile);
    activity.value = await getMyActivity(profile.id);
  } catch (error) {
    errorMessage.value =
      error instanceof Error ? error.message : '마이페이지를 불러오지 못했습니다.';
  } finally {
    loading.value = false;
  }
});

const deleteAccount = async () => {
  if (deleting.value) return;
  if (!deleteConfirmed.value) {
    errorMessage.value = '회원 탈퇴에 동의해 주세요.';
    return;
  }
  deleting.value = true;
  errorMessage.value = '';
  try {
    await deleteMyAccount({ password: deletePassword.value });
    logout();
    window.location.hash = '/board';
  } catch (error) {
    errorMessage.value =
      error instanceof Error ? error.message : '회원 탈퇴를 처리하지 못했습니다.';
  } finally {
    deleting.value = false;
  }
};

const reauthenticate = () => {
  logout();
  window.location.hash = '/login';
};
</script>

<template>
  <p v-if="loading" class="card muted" role="status">{{ t('불러오는 중...') }}</p>
  <section v-else-if="errorMessage && !user" class="auth-page card member-theme">
    <p class="error" role="alert">{{ errorMessage }}</p>
    <button class="btn" type="button" @click="reauthenticate">{{ t('다시 로그인') }}</button>
  </section>
  <div v-else-if="user && activity" class="mypage member-theme">
    <header class="mypage-heading">
      <p class="member-eyebrow">{{ t('윷토피아 · 나의 여행') }}</p>
      <h1>{{ t('마이페이지') }}</h1>
      <p class="member-description">{{ t('나의 윷토피아 여행 기록을 확인해보세요') }}</p>
      <div class="member-identity">
        <strong>{{ user.nickname }}님</strong><span>{{ user.email }}</span>
      </div>
    </header>

    <p v-if="activity.isMock" class="activity-demo-note">
      {{ t('예시 활동 기록 · 아래 보따리, 완주, 보상은 화면 미리보기용 데이터입니다.') }}
    </p>
    <div class="activity-summary" :aria-label="t('활동 요약')">
      <article
        v-for="card in summaryCards"
        :key="card.type"
        class="summary-card"
        :class="`summary-${card.type}`"
      >
        <h2>{{ card.title }}</h2>
        <p class="summary-count">
          {{ card.count }}<span>{{ card.unit }}</span>
        </p>
        <p>{{ card.caption }}</p>
      </article>
    </div>

    <section class="activity-panel" aria-labelledby="bag-title">
      <div class="panel-heading">
        <h2 id="bag-title">{{ t('나의 보따리') }}</h2>
        <span class="panel-caption">{{ t('최근 저장한 여행지 · 최대 3개') }}</span>
      </div>
      <ul v-if="activity.bag.length" class="bag-list">
        <li v-for="item in activity.bag" :key="item.id ?? item.name" class="bag-card">
          <span class="content-type">{{ item.contentType || t('여행지') }}</span>
          <h3>{{ item.name || t('이름 없는 여행지') }}</h3>
          <p>{{ item.region || t('지역 정보 없음') }}</p>
        </li>
      </ul>
      <p v-else class="activity-empty">
        {{ t('아직 보따리에 담은 여행지가 없어요. 마음에 드는 여행지를 저장해 보세요.') }}
      </p>
    </section>

    <section class="activity-panel" aria-labelledby="completion-title">
      <div class="panel-heading">
        <h2 id="completion-title">{{ t('완주 기록') }}</h2>
        <span class="panel-caption">{{ t('최근 완주 기록') }}</span>
      </div>
      <ul v-if="activity.completions.length" class="activity-list">
        <li
          v-for="(item, index) in activity.completions"
          :key="`${item.completedAt}-${index}`"
          class="completion-row"
        >
          <div>
            <h3>{{ t('{n}번째 윷토피아 완주', { n: item.roundNumber || '첫' }) }}</h3>
            <p>{{ item.places?.join(' → ') || t('여행 경로 정보 없음') }}</p>
          </div>
          <time :datetime="item.completedAt">{{ formatDate(item.completedAt) }}</time>
        </li>
      </ul>
      <p v-else class="activity-empty">
        {{ t('아직 완주 기록이 없어요. 첫 번째 윷토피아 여행을 기다리고 있어요.') }}
      </p>
    </section>

    <section class="activity-panel" aria-labelledby="reward-title">
      <div class="panel-heading">
        <h2 id="reward-title">{{ t('나의 보상함') }}</h2>
        <span class="panel-caption">{{ t('여행에서 만난 행운') }}</span>
      </div>
      <ul v-if="activity.rewards.length" class="activity-list">
        <li v-for="(item, index) in activity.rewards" :key="item.id ?? index" class="reward-row">
          <div>
            <h3>{{ item.name || t('보상') }}</h3>
            <p>
              {{ t('획득일') }}
              <time :datetime="item.acquiredAt">{{ formatDate(item.acquiredAt) }}</time>
            </p>
          </div>
          <span class="reward-status" :class="`status-${rewardState(item.status).className}`">{{
            rewardState(item.status).label
          }}</span>
        </li>
      </ul>
      <p v-else class="activity-empty">
        {{ t('아직 획득한 보상이 없어요. 여행 중 만날 즐거운 행운을 기대해 주세요.') }}
      </p>
    </section>

    <section class="activity-panel account-panel" aria-labelledby="account-title">
      <div class="panel-heading">
        <div>
          <p class="member-eyebrow">{{ t('나의 계정') }}</p>
          <h2 id="account-title">{{ t('계정 관리') }}</h2>
        </div>
        <a class="btn member-edit-button" href="#/mypage/edit">{{ t('내 정보 수정') }}</a>
      </div>
      <dl class="account-profile">
        <div>
          <dt>{{ t('닉네임') }}</dt>
          <dd>{{ user.nickname }}</dd>
        </div>
        <div>
          <dt>{{ t('이메일') }}</dt>
          <dd>{{ user.email }}</dd>
        </div>
      </dl>
      <details class="withdrawal" :open="props.section === 'withdrawal'">
        <summary>{{ t('회원 탈퇴') }}</summary>
        <p>{{ t('탈퇴하면 회원정보가 삭제되며 되돌릴 수 없습니다.') }}</p>
        <form @submit.prevent="deleteAccount">
          <label
            >{{ t('현재 비밀번호')
            }}<input
              v-model="deletePassword"
              type="password"
              autocomplete="current-password"
              required
          /></label>
          <label class="checkbox-label"
            ><input v-model="deleteConfirmed" type="checkbox" />
            {{ t('회원 탈퇴에 동의합니다.') }}</label
          >
          <button class="btn member-withdraw-button" type="submit" :disabled="deleting">
            {{ t('회원 탈퇴') }}
          </button>
        </form>
        <p class="error" role="alert">{{ errorMessage }}</p>
      </details>
    </section>
  </div>
</template>
