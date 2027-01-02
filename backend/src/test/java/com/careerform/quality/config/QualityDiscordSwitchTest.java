package com.careerform.quality.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Discord로 무엇을 보낼지 정하는 설정")
class QualityDiscordSwitchTest {

    private static final String WEBHOOK = "https://discord.com/api/webhooks/1/synthetic";
    private static final String MANAGEMENT_URL = "https://quality.example.test/quality/";

    @Test
    @DisplayName("스위치를 켜고 웹훅과 관리 주소가 있어도 09:20 필드 수 확인 요청은 따로 켜야 나간다")
    void dailyRequestStaysOffUnlessTurnedOn() {
        QualityDiscordSwitch discord = QualityDiscordSwitch.of(true, "prod", "prod", WEBHOOK, MANAGEMENT_URL, false);

        assertThat(discord.usable()).isTrue();
        assertThat(discord.dailyRequest()).isFalse();
    }

    @Test
    @DisplayName("09:20 요청을 켜는 값까지 켜면 그 요청도 나간다")
    void dailyRequestCanBeTurnedOn() {
        QualityDiscordSwitch discord = QualityDiscordSwitch.of(true, "prod", "prod", WEBHOOK, MANAGEMENT_URL, true);

        assertThat(discord.usable()).isTrue();
        assertThat(discord.dailyRequest()).isTrue();
    }

    @Test
    @DisplayName("스위치가 꺼져 있으면 09:20 요청을 켜는 값이 켜져 있어도 아무것도 보내지 않는다")
    void nothingIsSentWhileTheSwitchIsOff() {
        QualityDiscordSwitch discord = QualityDiscordSwitch.of(false, "prod", "prod", WEBHOOK, MANAGEMENT_URL, true);

        assertThat(discord.usable()).isFalse();
        assertThat(discord.dailyRequest()).isFalse();
    }

    @Test
    @DisplayName("웹훅이 없거나 관리 주소가 없거나 알림 환경이 아니면 보내지 않는다")
    void incompleteSettingsSendNothing() {
        assertThat(QualityDiscordSwitch.of(true, "prod", "prod", " ", MANAGEMENT_URL, true).usable()).isFalse();
        assertThat(QualityDiscordSwitch.of(true, "prod", "prod", WEBHOOK, "", true).usable()).isFalse();
        assertThat(QualityDiscordSwitch.of(true, "dev", "prod", WEBHOOK, MANAGEMENT_URL, true).usable()).isFalse();
    }
}
