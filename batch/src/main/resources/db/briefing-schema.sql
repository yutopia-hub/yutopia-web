-- 윷토피아 여행 데일리 브리핑 배치 테이블.
-- 애플리케이션 시작 시 spring.sql.init 으로 실행된다(IF NOT EXISTS 이므로 반복 실행해도 안전).
-- Spring Batch 메타데이터(BATCH_*) 테이블은 spring.batch.jdbc.initialize-schema 가 별도로 만든다.

CREATE TABLE IF NOT EXISTS briefing_news (
    news_id        BIGINT        NOT NULL AUTO_INCREMENT,
    source_code    VARCHAR(40)   NOT NULL,
    source_name    VARCHAR(100)  NOT NULL,
    publisher      VARCHAR(100),
    language       VARCHAR(10)   NOT NULL,
    title          VARCHAR(500)  NOT NULL,
    link           VARCHAR(1000) NOT NULL,
    link_hash      CHAR(64)      NOT NULL,
    title_hash     CHAR(64)      NOT NULL,
    description    TEXT,
    content        TEXT,
    content_level  VARCHAR(20)   NOT NULL,
    published_at   DATETIME,
    collected_at   DATETIME      NOT NULL,
    keyword_hits   VARCHAR(300),
    summary_status VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    title_ko       VARCHAR(500),
    title_en       VARCHAR(500),
    summary_ko     TEXT,
    category       VARCHAR(30),
    keywords       VARCHAR(300),
    ai_attempts    INT           NOT NULL DEFAULT 0,
    ai_error       VARCHAR(500),
    summarized_at  DATETIME,
    CONSTRAINT pk_briefing_news PRIMARY KEY (news_id),
    CONSTRAINT uk_briefing_news_link UNIQUE (link_hash),
    CONSTRAINT ck_briefing_news_status CHECK (summary_status IN ('PENDING', 'DONE', 'FALLBACK')),
    INDEX ix_briefing_news_status (summary_status, collected_at),
    INDEX ix_briefing_news_title (title_hash)
);

CREATE TABLE IF NOT EXISTS briefing_festival (
    festival_id  BIGINT       NOT NULL AUTO_INCREMENT,
    content_id   VARCHAR(20)  NOT NULL,
    title        VARCHAR(300) NOT NULL,
    address      VARCHAR(300),
    area_code    VARCHAR(10),
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    image_url    VARCHAR(500),
    tel          VARCHAR(100),
    lat          DOUBLE,
    lng          DOUBLE,
    collected_at DATETIME     NOT NULL,
    CONSTRAINT pk_briefing_festival PRIMARY KEY (festival_id),
    CONSTRAINT uk_briefing_festival_content UNIQUE (content_id)
);

CREATE TABLE IF NOT EXISTS briefing_report (
    report_id        BIGINT        NOT NULL AUTO_INCREMENT,
    job_execution_id BIGINT,
    trigger_type     VARCHAR(20),
    report_date      DATE          NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    news_fetched     INT           NOT NULL DEFAULT 0,
    news_saved       INT           NOT NULL DEFAULT 0,
    festivals_saved  INT           NOT NULL DEFAULT 0,
    ai_done          INT           NOT NULL DEFAULT 0,
    ai_fallback      INT           NOT NULL DEFAULT 0,
    ai_mode          VARCHAR(60),
    headline         TEXT,
    pdf_path         VARCHAR(500),
    warnings         VARCHAR(1000),
    error_message    VARCHAR(1000),
    started_at       DATETIME      NOT NULL,
    finished_at      DATETIME,
    CONSTRAINT pk_briefing_report PRIMARY KEY (report_id)
);
