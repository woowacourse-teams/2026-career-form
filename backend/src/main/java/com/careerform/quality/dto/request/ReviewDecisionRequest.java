package com.careerform.quality.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 검토 장 한 장의 확인.
 *
 * @param revision 장을 열 때 받은 값. 그 뒤 장의 내용이 달라졌으면 확인을 받지 않는다
 * @param excluded 체크를 푼 칸의 서명. 나머지 줄은 통과, 채우지 않는 칸은 채우지 않음으로 정해진다
 */
public record ReviewDecisionRequest(
    @NotBlank @Size(max = MAX_TEXT) String revision,
    @NotNull @Size(max = MAX_FIELDS) List<@NotBlank @Size(max = MAX_TEXT) String> excluded
) {

    private static final int MAX_TEXT = 64;
    private static final int MAX_FIELDS = 1_000;
}
