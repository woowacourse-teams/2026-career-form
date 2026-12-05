package com.careerform.notification.dto.response;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.careerform.notification.domain.DeliveryProgress;
import com.careerform.notification.domain.JobCategories.Role;
import com.careerform.notification.domain.JobPosting;
import com.careerform.notification.service.JobPostingService;

/** 목록 행. roles는 코드와 라벨 목록이며 레거시 공고는 roles를 생략하되 기존 자유 글자 role이 있으면 유지하고 role도 null일 때만 생략한다. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobPostingRowResponse(
    String id,
    String company,
    String role,
    List<RoleView> roles,
    String link,
    Instant opensAt,
    Instant closesAt,
    Instant registeredAt,
    Instant scheduledAt,
    DeliveryProgress progress
) {
    public static JobPostingRowResponse from(JobPostingService.Row row) {
        JobPosting posting = row.posting();
        return new JobPostingRowResponse(
            posting.id(), posting.company(), posting.role(), roleViews(row.roles()), posting.link(), posting.opensAt(),
            posting.closesAt(), posting.registeredAt(), posting.scheduledAt(), row.progress());
    }

    private static List<RoleView> roleViews(List<Role> roles) {
        if (roles == null) {
            return null;
        }
        return roles.stream().map(role -> new RoleView(role.code(), role.label())).toList();
    }
}
