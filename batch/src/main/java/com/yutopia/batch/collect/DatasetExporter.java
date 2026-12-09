package com.yutopia.batch.collect;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.TravelNews;

/**
 * 실행마다 정제된 수집 데이터셋을 CSV(UTF-8 BOM, 엑셀 호환)로 남긴다.
 * 기사 본문은 저작권을 고려해 내보내지 않고 메타데이터와 짧은 설명만 기록한다.
 */
@Component
public class DatasetExporter {
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path dir;

    public DatasetExporter(BriefingProperties properties) {
        this.dir = Path.of(properties.collect().datasetDir());
    }

    public Path exportNews(List<TravelNews> news, LocalDateTime at) throws IOException {
        return write("news-" + at.format(FILE_TS) + ".csv",
                List.of("source", "publisher", "language", "published_at", "content_level", "keyword_hits", "title",
                        "description", "link"),
                news,
                n -> List.of(n.getSourceCode(), n.getPublisher(), n.getLanguage(), String.valueOf(n.getPublishedAt()),
                        n.getContentLevel().name(), nz(n.getKeywordHits()), n.getTitle(),
                        nz(NewsCleaner.clip(n.getDescription(), 200)), n.getLink()));
    }

    public Path exportFestivals(List<Festival> festivals, LocalDateTime at) throws IOException {
        return write("festivals-" + at.format(FILE_TS) + ".csv",
                List.of("content_id", "title", "start_date", "end_date", "address", "area_code", "tel"),
                festivals,
                f -> List.of(f.getContentId(), f.getTitle(), String.valueOf(f.getStartDate()),
                        String.valueOf(f.getEndDate()), nz(f.getAddress()), nz(f.getAreaCode()), nz(f.getTel())));
    }

    private <T> Path write(String fileName, List<String> header, List<T> rows, Function<T, List<String>> mapper)
            throws IOException {
        Files.createDirectories(dir);
        Path target = dir.resolve(fileName);
        try (Writer w = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            w.write('﻿');
            writeRow(w, header);
            for (T row : rows) {
                writeRow(w, mapper.apply(row));
            }
        }
        return target;
    }

    private static void writeRow(Writer w, List<String> values) throws IOException {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                w.write(',');
            }
            w.write(escape(values.get(i)));
        }
        w.write("\r\n");
    }

    static String escape(String value) {
        String v = value == null ? "" : value;
        // 스프레드시트 수식 주입 방지: 외부 데이터가 =,+,@ 로 시작하면 문자로 취급되게 한다.
        if (!v.isEmpty() && "=+@\t".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}
