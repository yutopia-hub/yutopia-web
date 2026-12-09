# 🪵 윷토피아 YUTOPIA

> **윷을 던지며 떠나는 나만의 국내 여행 보드게임**
> 여행지를 보따리에 담고 → 윷판에 올리고 → 윷을 던져 한 칸씩 여행합니다.

SSAFY 관통 프로젝트 6팀 · **Vue 3 + TypeScript + Vite** 프론트엔드 + **Spring Boot + MyBatis** 백엔드

🔗 배포(프론트): **[yutopia-web.vercel.app](https://yutopia-web.vercel.app/#/board)**

![윷판](frontend/docs/screenshots/01-board.png)

<br>

## 🏗 아키텍처

```mermaid
flowchart LR
    subgraph Browser["브라우저 (frontend/)"]
        UI[Vue SFC<br/>pages · components] --> Composable[composables<br/>route · auth · carrier]
        Composable --> Store[store<br/>auth · carrier]
        UI --> API[src/api/*Api.js]
        Store -. 변경 감지 .-> Sync[carrierSyncApi]
    end
    API -->|"/api/auth · /api/members/me · /api/places"| BE
    Sync -->|"/api/members/me/favorites"| BE
    subgraph BE["Spring Boot (backend/)"]
        C[controller] --> S[service] --> D[MyBatis DAO] --> DB[(MySQL<br/>yutopia)]
    end
    API -->|키 직접 사용| Tour[TourAPI · 카카오맵 · 날씨]
    API --> Fn["Vercel 함수 frontend/api/*<br/>OpenAI · 카카오 길찾기 · OpenWeatherMap"]
```

| 영역 | 담당 |
| --- | --- |
| **frontend** | 화면, 윷판 게임, 알고리즘(TSP·날씨 점수화·맞춤 추천), 외부 API, 서버 키를 숨기는 서버리스 함수 |
| **backend** | 회원·인증(PBKDF2 + HMAC 토큰), 보따리(찜) 저장, DB에 적재한 여행지 조회 REST API |
| **batch** | Spring Batch 여행 데일리 브리핑: 여행 뉴스 RSS·TourAPI 축제 수집 → MySQL 저장 → AI 요약·번역 → PDF, 매일 07:00 자동 실행 |

프론트 화면은 모두 Vue 3 SFC와 `<script setup lang="ts">`로 구성합니다. API·추천 알고리즘·스토어의 검증된 순수 JavaScript 모듈은 Vue 화면 계층과 분리해 그대로 재사용합니다. `VITE_API_BASE_URL`이 있으면 백엔드에 연결하고, 없으면 회원·인증 기능이 브라우저 목업(localStorage)으로 동작합니다.

<br>

## 🚀 한 번에 실행하기

**필요한 것**: Node 20.19+ 또는 22.12+, Java 21+, MySQL 8.0.16+

```bash
# 1) DB 만들기 + 샘플 데이터 (서울·부산·제주 관광지 30곳)
cd backend
mysql -u ssafy -p --default-character-set=utf8mb4 < src/main/resources/db/schema.sql
mysql -u ssafy -p --default-character-set=utf8mb4 yutopia < src/main/resources/db/seed.sql

# 2) 백엔드 실행 → http://localhost:8080
./mvnw spring-boot:run            # Windows: .\mvnw.cmd spring-boot:run

# 3) 프론트 실행 → http://localhost:5173
cd ../frontend
npm install
cp .env.example .env.local        # VITE_API_BASE_URL=http://localhost:8080
npm run dev
```

> DB 계정 기본값은 `ssafy / ssafy`예요. 다른 계정은 환경변수 `YUTOPIA_DB_USERNAME`, `YUTOPIA_DB_PASSWORD`로 지정해요. ⚠ `schema.sql`은 기존 `yutopia` DB를 지우고 새로 만들어요.

<br>

## 📁 저장소 구조

```
yutopia/
├─ frontend/                 Vue 3 + TypeScript + Vite
│  ├─ api/                   Vercel 서버리스 함수 (서버 전용 키)
│  ├─ src/
│  │  ├─ algorithm/          TSP · 날씨 정책 · recommendation/(맞춤 윷판 추천)
│  │  ├─ api/                외부·백엔드 통신 (+ mock/ 목업)
│  │  ├─ pages/              라우트별 Vue SFC
│  │  ├─ components/         공통 Vue SFC
│  │  ├─ composables/        해시 라우팅·인증·보따리 Vue 어댑터
│  │  └─ store/ i18n/ styles/ utils/
│  ├─ tests/                 node:test 단위 테스트
│  ├─ scripts/               브라우저 스모크·벤치마크
│  ├─ src/main.ts            Vue 애플리케이션 진입점
│  ├─ src/App.vue            앱 셸과 페이지 라우팅
│  └─ tsconfig.json          Vue·TypeScript 검사 설정
│  └─ docs/                  설계 문서 · 스크린샷
├─ backend/                  Spring Boot 4 + MyBatis
│  ├─ src/main/java/com/yutopia/
│  │  ├─ controller/         REST API (+ dto/)
│  │  ├─ service/            비즈니스 로직 · 검증
│  │  ├─ model/dao, dto/     MyBatis DAO · DB 엔티티
│  │  ├─ security/           비밀번호 해시 · 토큰 · 인증 인터셉터
│  │  ├─ config/ exception/  CORS·인터셉터 등록 · 공통 오류 응답
│  ├─ src/main/resources/    mappers/ · db/(schema·seed)
│  └─ scripts/               테스트 DB 준비 · TourAPI 수집 (Python)
├─ batch/                    Spring Batch 6 + Scheduler + Spring AI + Jsoup + Openhtmltopdf
│  ├─ src/main/java/com/yutopia/batch/
│  │  ├─ config/ tasklet/    Job·Step 정의 · Step별 Tasklet
│  │  ├─ scheduler/          cron 자동 실행 · 1회 실행
│  │  ├─ collect/ ai/ pdf/   수집·정제 · AI 요약 · PDF 생성
│  │  └─ domain/ dao/        엔티티 · MyBatis DAO
│  ├─ docs/REPORT.md         고찰 보고서
│  └─ sample-output/         실제 실행 PDF · 수집 데이터셋
└─ .github/workflows/ci.yml  프론트 lint·test·build / 백엔드·배치 MySQL 통합 테스트
```

## 📚 상세 문서

- **[frontend/README.md](frontend/README.md)**: 기능, 적용 알고리즘 3개, 화면, 환경변수
- **[backend/README.md](backend/README.md)**: REST API 명세, DB, 테스트
- **[batch/README.md](batch/README.md)**: Spring Batch 여행 데일리 브리핑 (실행 방법, Job 구조, 요구사항 대응) · [고찰 보고서](batch/docs/REPORT.md)

## ✅ 검증

| 대상 | 명령 | 결과 |
| --- | --- | --- |
| 프론트 타입 | `npm run typecheck` | `vue-tsc --noEmit` 통과 |
| 프론트 정적·단위·빌드 | `npm run lint && npm test && npm run build` | 단위 테스트 68/68 (유토 14개 포함), 프로덕션 빌드 통과 |
| 프론트 브라우저 | Vite + 디버깅 포트 9222 브라우저 실행 후 `node scripts/check-vue-smoke.js` | 주요 라우트, 보드 패널, 언어, 지도 시트·메뉴, 인증 폼 검증 통과 |
| 백엔드 | `./mvnw test` (실제 MySQL `yutopia_test`) | DAO 60 + API 흐름 4 + 컨텍스트 1 = **65/65** |
| 배치 | `cd batch && ./mvnw test` (로컬 H2, CI는 MySQL 8) | Job 통합 5 + 스케줄러 1 + 단위 21 = **27/27** (로컬) |
