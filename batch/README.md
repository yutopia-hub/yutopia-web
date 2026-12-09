# 🗞 YUTOPIA Batch: 여행 데일리 브리핑

윷토피아 **Spring Batch 프로젝트**(특화 모듈 PJT, Java Track)입니다.
국내 여행 뉴스(RSS)와 공공 API 축제 정보(TourAPI)를 **매일 자동으로 수집**합니다. 수집한 데이터를 정제해 **MySQL에 저장**하고, **생성형 AI로 요약·번역**한 뒤 **PDF 브리핑 문서**로 만듭니다.

| 항목 | 내용 |
| --- | --- |
| 주제(자율 도메인) | 여행 서비스 윷토피아 사용자를 위한 "오늘의 국내 여행 소식 + 다가오는 축제" 브리핑 |
| 스택 | Java 21 · Spring Boot 4.1 · **Spring Batch 6** · Spring Scheduler · **MyBatis** · **Jsoup** · **Openhtmltopdf** · Spring AI 2.0(OpenAI) · MySQL 8 |
| 실행 주기 | 매일 07:00 (Asia/Seoul), `BRIEFING_CRON`으로 변경 |
| 결과물 | `output/reports/travel-briefing-yyyyMMdd-HHmm.pdf` (+ HTML), `output/dataset/*.csv`, DB 실행 이력 |
| 고찰 보고서 | **[docs/REPORT.md](docs/REPORT.md)** |
| 샘플 결과 | [sample-output/](sample-output/): 실제 RSS와 생성형 AI(gpt-4o-mini, SSAFY GMS 경유)로 실행한 PDF와 수집 데이터셋 |

<img src="docs/images/sample-report-page1.png" width="520" alt="생성된 PDF 1페이지" />

<br>

## ✅ 요구사항 대응

| 번호 | 요구사항 | 구현 | 위치 |
| --- | --- | --- | --- |
| F901 | 데이터 수집 (필수) | RSS 4개(Google 뉴스 한/영, 연합뉴스) + TourAPI 행사정보, Jsoup으로 XML/HTML 파싱. 연합뉴스는 기사 본문까지 보강 | `tasklet/CollectNewsTasklet`, `CollectFestivalTasklet`, `collect/*` |
| F902 | 데이터 가공·저장 (필수) | HTML·엔티티·기자 서명 제거, 언론사 분리, 기간/키워드 필터, 링크·제목 해시로 중복 제거 → MyBatis로 저장 | `collect/NewsCleaner`, `dao/*`, `mappers/*.xml` |
| F903 | AI 요약/번역 (필수) | Spring AI `ChatClient`로 한국어 요약 + 한↔영 제목 번역 + 분류·키워드(JSON → record). 재시도·서킷 브레이커(인증 오류는 즉시 차단)·규칙 기반 대체, 결과는 DB에 업데이트 | `ai/*`, `tasklet/SummarizeNewsTasklet` |
| F904 | PDF 생성 (필수) | HTML 템플릿을 Jsoup DOM으로 채운 뒤 Openhtmltopdf로 변환. 나눔고딕을 임베드해 한글이 깨지지 않음 | `pdf/*`, `templates/briefing-report.html` |
| F905 | 스케줄 자동 실행 (필수) | `@Scheduled(cron)`으로 사용자 요청 없이 실행, 중복 실행 방지 | `scheduler/*` |
| F906 | 고찰 보고서 (심화) | 배치 흐름, 수집 방식, 장점/한계, 데이터 품질이 AI에 미친 영향, 운영 개선점 | [docs/REPORT.md](docs/REPORT.md) |

<br>

## 🔁 Job 구조

```mermaid
flowchart LR
    S([Scheduler<br/>매일 07:00]) --> J
    subgraph J[travelBriefingJob]
        direction LR
        A[collectNewsStep<br/>RSS 수집·정제·저장] --> B[collectFestivalStep<br/>TourAPI 축제]
        B --> C[summarizeNewsStep<br/>AI 요약·번역]
        C --> D[generateReportStep<br/>PDF 생성]
    end
    A -. "news.saved, news.sourceErrors" .-> C
    C -. "briefing.headline, ai.mode" .-> D
    J --> L[BriefingJobListener<br/>briefing_report 저장]
```

- Job 1개에 Step 4개를 두고, Step마다 **Tasklet 1개**를 둡니다.
- **Step 간 데이터 전달**: 각 Tasklet은 자기 Step의 `ExecutionContext`에 값을 쓰고, `ExecutionContextPromotionListener`가 이 값을 Job `ExecutionContext`로 올립니다. 다음 Step과 리스너는 Job `ExecutionContext`에서 값을 읽습니다(키 목록: `config/BatchContextKeys`).
- **실패 정책**
  - 뉴스 소스는 하나가 실패해도 계속 수집합니다. 모든 소스가 실패하면 Job을 FAILED로 끝냅니다.
  - 축제 API가 실패하면 경고만 남기고 다음 Step으로 넘어갑니다.
  - AI가 실패하면 규칙 기반 요약으로 대체합니다.

<br>

## 🚀 실행 방법

**준비**: Java 21+, MySQL 8.0.16+ (STS에서는 `Import > Existing Maven Projects`로 `batch/`를 엽니다)

```bash
cd batch
cp .env.example .env          # 키 입력(선택). backend/.env가 있으면 그 값도 자동으로 읽습니다.
```

| 환경변수 | 기본값 | 설명 |
| --- | --- | --- |
| `YUTOPIA_DB_USERNAME` / `_PASSWORD` | `ssafy` / `ssafy` | DB 계정(백엔드와 공용) |
| `BRIEFING_DB_URL` | `localhost:3306/yutopia_batch` | 배치 전용 스키마. 없으면 자동 생성(`createDatabaseIfNotExist`) |
| `spring.profiles.active=ai` + `OPENAI_API_KEY` | 꺼짐 | 생성형 AI 요약. 없으면 규칙 기반 요약으로 동작 |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | OpenAI 호환 엔드포인트. SSAFY GMS 키(`S16P...`)는 `https://gms.ssafy.io/gmsapi/api.openai.com/v1` |
| `OPENAI_MODEL` | `gpt-4o-mini` | 요약 모델 |
| `TOUR_API_SERVICE_KEY` | 없음 | 공공데이터포털 TourAPI 키. 없으면 축제 Step을 건너뜀 |
| `BRIEFING_CRON` | `0 0 7 * * *` | 실행 주기 (초 분 시 일 월 요일) |
| `BRIEFING_STARTUP_RUN` | `none` | `run`: 기동 직후 1회 실행 후 스케줄 대기 · `run-and-exit`: 1회 실행 후 종료 |

```bash
# ① 지금 1회 실행하고 종료 (시연·제출용 PDF 생성). 성공하면 exit 0, 실패하면 exit 1
./mvnw spring-boot:run -Dspring-boot.run.arguments=--briefing.startup-run=run-and-exit

# ② 스케줄러 모드: 대기하다가 cron 시각마다 실행
./mvnw spring-boot:run

# 시연: 1분마다 실행
./mvnw spring-boot:run "-Dspring-boot.run.arguments=--briefing.schedule.cron=0 * * * * *"
```

> Windows PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--briefing.startup-run=run-and-exit"`
> STS: `YutopiaBatchApplication` → Run As → Spring Boot App, Program arguments에 `--briefing.startup-run=run-and-exit`

실행 로그 예시(실제 RSS + AI, `sample-output/` 생성 실행):

```
[수집] google-news-ko: 원본 63건 → 정제 63건(제외 0), 이번 소스 신규 8건
[수집] yonhap-culture: 원본 120건 → 정제 20건(제외 100), 이번 소스 신규 8건
[수집] 완료 - 조회 281건, 신규 저장 32건, 중복 2건, 제외 100건, 본문 보강 8건
[축제] TourAPI 키가 없거나 비활성화되어 건너뜁니다(TOUR_API_SERVICE_KEY).
[요약] 모드=OpenAI gpt-4o-mini 대상 32건 → AI 15건, 규칙 기반 17건
[리포트] 기사 12건 · 축제 0건 → .../output/reports/travel-briefing-20261209-1357.pdf
===== travelBriefingJob 종료: COMPLETED | 수집 281 · 신규 32 · 축제 0 · AI 15 · 대체 17 =====
```

AI 호출은 실행당 `briefing.ai.max-items-per-run`(기본 15건)으로 제한합니다. 본문 > RSS 요약문 > 제목만 순서로 AI에 배정하고, 상한을 넘은 기사는 규칙 기반으로 채워 리포트에서 빠지지 않게 합니다. 이 기사들은 다음 실행에서 AI로 다시 요약합니다.

<br>

## 🧱 패키지 구조

```
src/main/java/com/yutopia/batch/
├─ config/      BriefingJobConfig(Job·Step 정의) · BriefingProperties(briefing.*) · BatchContextKeys
├─ tasklet/     CollectNews · CollectFestival · SummarizeNews · GenerateReport (Step별 작업)
├─ scheduler/   BriefingScheduler(@Scheduled) · BriefingJobRunner(JobOperator 실행·중복 방지) · StartupJobRunner
├─ collect/     JsoupHttpFetcher · RssFeedParser · NewsCleaner · ArticleBodyExtractor · TourApiFestivalClient · DatasetExporter
├─ ai/          SpringAiSummaryClient(ChatClient) · BriefingPrompts · NewsSummaryService(재시도·서킷) · RuleBasedSummarizer
├─ pdf/         BriefingHtmlRenderer(Jsoup DOM) · PdfGenerator(Openhtmltopdf + 나눔고딕)
├─ domain/      TravelNews · Festival · BriefingReport · NewsSummary · NewsCategory · ContentLevel · SummaryStatus
├─ dao/         TravelNewsDao · FestivalDao · BriefingReportDao (MyBatis @Mapper)
└─ listener/    BriefingJobListener (실행 결과 저장)
src/main/resources/
├─ application.yml / application-ai.yml   수집 소스·주기·AI·리포트 설정
├─ db/briefing-schema.sql                  서비스 테이블 (IF NOT EXISTS)
├─ mappers/*.xml                           MyBatis SQL
├─ templates/briefing-report.html          PDF 레이아웃(CSS)
└─ fonts/                                  NanumGothic (SIL OFL 1.1, OFL.txt 포함)
```

### DB 테이블

| 테이블 | 내용 |
| --- | --- |
| `briefing_news` | 정제된 기사 + 요약 상태(`PENDING`/`DONE`/`FALLBACK`), 한/영 제목, 요약, 분류, 키워드, AI 시도 횟수·오류 |
| `briefing_festival` | TourAPI 축제 (content_id 기준 upsert) |
| `briefing_report` | 실행 1회당 1행: 상태, 건수, AI 모드, 헤드라인, PDF 경로, 경고·오류 |
| `BATCH_*` | Spring Batch 메타데이터 (Job/Step 실행 이력, read/write count, ExecutionContext) |

수집 소스와 키워드는 코드를 고치지 않고 `application.yml`의 `briefing.sources`, `briefing.collect.keywords`에서 바꿉니다.

<br>

## 🧪 테스트

```bash
./mvnw test
```

외부 HTTP는 직접 만든 fixture(`src/test/resources/fixtures`)로, 생성형 AI는 stub으로 바꿔서 실행합니다. DB는 로컬에서는 H2(MySQL 호환 모드)를 쓰고, CI에서는 실제 MySQL 8을 씁니다. 네트워크와 API 키는 필요 없습니다.

| 테스트 | 검증 내용 | 개수 |
| --- | --- | ---: |
| `BriefingJobIntegrationTest` | 4 Step 전체 실행, 필터·중복 제거, 본문 보강, AI 성공/대체, Step 간 데이터 전달, PDF 한글 텍스트 추출, 실행 이력 저장, 재실행 멱등성, 서킷 브레이커, 축제 API 실패 허용, 전체 소스 실패 시 FAILED | 5 |
| `BriefingSchedulerTest` | cron 시각에 사용자 요청 없이 Job 실행 (테스트에서는 매초) | 1 |
| `NewsCleanerTest` · `RssFeedParserTest` · `TourApiFestivalClientTest` | 정제 규칙, URL 형태 언론사, CDATA·날짜 파싱, TourAPI 오류 응답, 인증키 인코딩, 오류 메시지에서 키 숨김 | 13 |
| `NewsSummaryServiceTest` | AI 비활성화, 재시도 후 성공, 응답 정규화, 빈 응답 거부, 서킷 브레이커, 인증 오류 즉시 차단, 헤드라인 대체, 제목만 입력 표시 보장, 실행당 AI 상한 | 8 |
| **합계** | | **27** |

### 검증 범위

| 항목 | 상태 |
| --- | --- |
| 단위·통합 테스트 27개 | ✅ 로컬 통과 (Java 24, H2) |
| 실제 RSS 4개 수집 → 정제 → 저장 → 요약 → PDF | ✅ 로컬 실행 성공 (`sample-output/`). 로컬 MySQL 계정이 없어 DB는 H2 파일 DB로 대체 |
| MySQL 8 스키마·SQL | ⏳ CI `batch` 잡에서 같은 테스트를 MySQL 8로 실행하도록 구성 (PR에서 확인 필요) |
| 생성형 AI 연동 | ✅ SSAFY GMS(gpt-4o-mini)로 실제 요약·번역·분류·헤드라인 생성 확인 (`sample-output/`). 일시적 I/O 오류는 재시도로 회복됐고, 가짜 키로는 401 → 즉시 서킷 차단 → 규칙 기반 대체 → PDF 생성(exit 0)을 확인했습니다 |
| TourAPI 실제 호출 | ⏳ 미검증. 응답 파싱·오류 처리는 fixture로 테스트했습니다 |

<br>

## 📦 제출물

| 산출물 | 위치 |
| --- | --- |
| 소스코드 | `batch/` 전체 |
| 수집한 데이터셋 | [sample-output/news-20261209-135658.csv](sample-output/news-20261209-135658.csv) (실행마다 `output/dataset/`에 생성) |
| 생성된 PDF | [sample-output/travel-briefing-20261209-1357.pdf](sample-output/travel-briefing-20261209-1357.pdf). 실제 RSS + 생성형 AI(gpt-4o-mini) 요약본 |
| 고찰 보고서 | [docs/REPORT.md](docs/REPORT.md) |

제출 파일명 형식: `Batch_[주제명]_지역_반_성명1_성명2.zip`
