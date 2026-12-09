package com.yutopia.batch.collect;

import java.io.IOException;

/** 외부 HTTP 조회 추상화. 테스트에서는 고정 응답(fixture)으로 대체해 네트워크 없이 배치를 검증한다. */
public interface HttpFetcher {
    String fetch(String url) throws IOException;
}
