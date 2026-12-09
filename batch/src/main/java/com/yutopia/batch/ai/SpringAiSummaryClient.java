package com.yutopia.batch.ai;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsSummary;
import com.yutopia.batch.domain.TravelNews;

/**
 * Spring AI ChatClient 구현(ai 프로필). 벤더 공통 추상화를 사용하므로 모델 교체 시 설정만 바꾸면 된다.
 * 기사 요약은 entity() 로 JSON 응답을 {@link NewsSummary} record 로 바로 변환한다.
 */
@Component
@Profile("ai")
public class SpringAiSummaryClient implements SummaryClient {
    private final ChatClient chatClient;
    private final String modelName;

    public SpringAiSummaryClient(ChatClient.Builder builder,
            @Value("${spring.ai.openai.chat.model:gpt-4o-mini}") String model) {
        this.chatClient = builder.build();
        this.modelName = "OpenAI " + model;
    }

    @Override
    public String modelName() {
        return modelName;
    }

    @Override
    public NewsSummary summarize(TravelNews news) {
        NewsSummary summary = chatClient.prompt()
                .system(BriefingPrompts.NEWS_SYSTEM)
                .user(BriefingPrompts.newsUser(news))
                .call()
                .entity(NewsSummary.class);
        if (summary == null) {
            throw new IllegalStateException("AI 응답이 비어 있습니다.");
        }
        return summary;
    }

    @Override
    public String writeHeadline(List<TravelNews> news, List<Festival> festivals) {
        return chatClient.prompt()
                .system(BriefingPrompts.HEADLINE_SYSTEM)
                .user(BriefingPrompts.headlineUser(news, festivals))
                .call()
                .content();
    }
}
