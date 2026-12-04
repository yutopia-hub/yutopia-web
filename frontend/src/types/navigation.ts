export type AppRouteName =
  | 'board'
  | 'map'
  | 'place-detail'
  | 'mypage'
  | 'member-edit'
  | 'login'
  | 'signup'
  | 'forgot-password'
  | 'not-found';

export interface AppRouteLocation {
  fullPath: string;
  path: string;
  name: AppRouteName;
  params: Record<string, string>;
  query: Record<string, string>;
}
