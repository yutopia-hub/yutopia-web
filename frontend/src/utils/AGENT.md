# utils/

입력과 출력이 분명한 순수 헬퍼를 둔다. UI 렌더링과 DOM 조작 코드는 두지 않는다.

- `format.js`: 날짜·문자열 포맷
- `validators.js`: 폼 검증
- `storage.js`: localStorage 직렬화 래퍼
- `yutoEvidence.js`: 외부 채팅 근거 데이터와 URL 정규화

Vue 템플릿이 문자열을 기본 이스케이프하므로 HTML 생성·이스케이프 기반 렌더링을 새로 추가하지 않는다.
