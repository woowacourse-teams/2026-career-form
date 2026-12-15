package com.careerform.formanalysis.ai.analyzer.choice;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChoiceFieldSettingsTest {

    @Test
    @DisplayName("섹션 병렬 수 1 이상, 배치 크기 1~128이면 만든다")
    void acceptsBoundaryValues() {
        assertThatCode(() -> new ChoiceFieldSettings(1, 1)).doesNotThrowAnyException();
        assertThatCode(() -> new ChoiceFieldSettings(3, 128)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("섹션 병렬 수가 0이면 칸을 하나도 분석하지 않으므로 거부한다")
    void rejectsZeroSectionConcurrency() {
        assertThatThrownBy(() -> new ChoiceFieldSettings(0, 5))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("배치 크기가 0이면 배치 반복이 끝나지 않으므로 거부한다")
    void rejectsZeroFieldBatchSize() {
        assertThatThrownBy(() -> new ChoiceFieldSettings(3, 0))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("배치 크기가 128을 넘으면 거부한다")
    void rejectsFieldBatchSizeOverLimit() {
        assertThatThrownBy(() -> new ChoiceFieldSettings(3, 129))
            .isInstanceOf(IllegalStateException.class);
    }
}
