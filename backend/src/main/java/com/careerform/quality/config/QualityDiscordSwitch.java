package com.careerform.quality.config;

/**
 * Discord로 무엇을 보낼지. 설정에서 한 번 정해 일일 작업과 검토 대기 알림이 같이 쓴다.
 *
 * @param usable 스위치가 켜져 있고 이 환경이 알림 환경이며 웹훅과 관리 주소가 있어 보낼 수 있는지
 * @param dailyRequest 09:20 필드 수 확인 요청도 보낼지. 보낼 수 있는 환경에서도 따로 켜야 나간다
 */
public record QualityDiscordSwitch(boolean usable, boolean dailyRequest) {

    public static QualityDiscordSwitch of(
        boolean enabled,
        String environment,
        String notificationEnvironment,
        String webhook,
        String managementUrl,
        boolean dailyRequestEnabled
    ) {
        boolean usable = enabled && environment.equals(notificationEnvironment) && !webhook.isBlank()
            && !managementUrl.isBlank();
        return new QualityDiscordSwitch(usable, usable && dailyRequestEnabled);
    }
}
