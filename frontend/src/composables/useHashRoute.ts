import { onBeforeUnmount, onMounted, readonly, ref } from 'vue';

import type { AppRouteLocation, AppRouteName } from '../types/navigation';

interface RouteDefinition {
  name: AppRouteName;
  pattern: RegExp;
  paramNames?: string[];
}

const routes: RouteDefinition[] = [
  { name: 'board', pattern: /^\/board(?:\/([^/]+))?$/, paramNames: ['id'] },
  { name: 'map', pattern: /^\/map$/ },
  { name: 'place-detail', pattern: /^\/map\/details\/([^/]+)$/, paramNames: ['id'] },
  { name: 'mypage', pattern: /^\/mypage$/ },
  { name: 'member-edit', pattern: /^\/mypage\/edit$/ },
  { name: 'login', pattern: /^\/login$/ },
  { name: 'signup', pattern: /^\/signup$/ },
  { name: 'forgot-password', pattern: /^\/forgot-password$/ },
];

function decode(value: string): string {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}

function readLocation(): AppRouteLocation {
  const raw = window.location.hash.replace(/^#/, '') || '/board';
  const [rawPath, rawQuery = ''] = raw.split('?');
  const path = rawPath === '/' ? '/board' : rawPath;
  const query = Object.fromEntries(new URLSearchParams(rawQuery));

  for (const route of routes) {
    const match = path.match(route.pattern);
    if (!match) continue;

    const params = Object.fromEntries(
      (route.paramNames ?? []).map((name, index) => [name, decode(match[index + 1] ?? '')]),
    );

    return { fullPath: raw, path, name: route.name, params, query };
  }

  return { fullPath: raw, path, name: 'not-found', params: {}, query };
}

/** Vue Router를 추가하지 않고 기존 hash URL 계약을 유지하는 최소 라우터입니다. */
export function useHashRoute() {
  const route = ref<AppRouteLocation>(readLocation());

  const syncRoute = () => {
    route.value = readLocation();
  };

  onMounted(() => {
    if (!window.location.hash || window.location.hash === '#/') {
      window.location.replace('#/board');
    }
    window.addEventListener('hashchange', syncRoute);
  });

  onBeforeUnmount(() => window.removeEventListener('hashchange', syncRoute));

  return readonly(route);
}
