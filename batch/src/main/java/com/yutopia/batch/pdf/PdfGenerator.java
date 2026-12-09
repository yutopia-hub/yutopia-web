package com.yutopia.batch.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.jsoup.helper.W3CDom;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.slf4j.Slf4jLogger;
import com.openhtmltopdf.util.XRLog;

/**
 * openhtmltopdf 로 HTML → PDF 변환(F904).
 * 한글 표시를 위해 나눔고딕(OFL)을 클래스패스에서 임베드(서브셋)한다. 서버에 한글 폰트가 없어도 동일하게 출력된다.
 * 임시 파일에 먼저 쓰고 원자적으로 이동해, 실패 시 깨진 PDF 가 남지 않게 한다.
 */
@Component
public class PdfGenerator {
    static final String FONT_FAMILY = "NanumGothic";

    static {
        // openhtmltopdf 기본 JUL 콘솔 로그 대신 SLF4J(logback)로 보내 logging.level 설정을 따르게 한다.
        XRLog.setLoggerImpl(new Slf4jLogger());
    }

    public Path write(org.jsoup.nodes.Document html, Path target) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, ".briefing-", ".pdf.tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) {
                PdfRendererBuilder builder = new PdfRendererBuilder();
                builder.useFastMode();
                builder.useFont(() -> font("fonts/NanumGothic-Regular.ttf"), FONT_FAMILY, 400, FontStyle.NORMAL, true);
                builder.useFont(() -> font("fonts/NanumGothic-Bold.ttf"), FONT_FAMILY, 700, FontStyle.NORMAL, true);
                builder.withW3cDocument(new W3CDom().fromJsoup(html), dir.toUri().toString());
                builder.toStream(out);
                builder.run();
            }
            return Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static InputStream font(String path) {
        try {
            return new ClassPathResource(path).getInputStream();
        } catch (IOException e) {
            throw new UncheckedIOException("폰트를 찾을 수 없습니다: " + path, e);
        }
    }
}
