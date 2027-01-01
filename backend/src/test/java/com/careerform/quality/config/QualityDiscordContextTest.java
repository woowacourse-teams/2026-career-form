package com.careerform.quality.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.service.review.ReviewNotifier;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test?serverSelectionTimeoutMS=200",
    "career-form.llm.enabled=false",
    "management.health.mongodb.enabled=false",
    "management.metrics.tags.env=prod",
    "career-form.quality.enabled=true",
    "career-form.quality.management-url=https://quality.example.test/quality/",
    "career-form.quality.discord.enabled=true",
    "career-form.quality.discord.environment=prod",
    "career-form.quality.discord.webhook=https://discord.com/api/webhooks/1/synthetic",
    "career-form.quality.review.notify-ms=3600000"
})
@MockitoBean(name = "startupPolicySeeder", types = ApplicationRunner.class)
@MockitoBean(name = "hplaceFormPolicySeeder", types = ApplicationRunner.class)
@Import(QualityDiscordContextTest.Fakes.class)
@DisplayName("Discord 스위치를 켠 환경")
class QualityDiscordContextTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private QualityDiscordSwitch discord;

    @TestConfiguration(proxyBeanMethods = false)
    static class Fakes {

        @Bean
        @Primary
        ReviewStore memoryReviewStore() {
            return new InMemoryReviewStore();
        }
    }

    @Test
    @DisplayName("스위치를 켜도 09:20 필드 수 확인 요청은 기본값이 꺼져 있어 나가지 않고 검토 대기 알림만 조립된다")
    void onlyReviewNotificationIsSent() {
        assertThat(discord.usable()).isTrue();
        assertThat(discord.dailyRequest()).isFalse();
        assertThat(context.getBeansOfType(ReviewNotifier.class)).hasSize(1);
    }
}
