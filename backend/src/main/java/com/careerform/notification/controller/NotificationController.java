package com.careerform.notification.controller;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.notification.client.VapidKeys;
import com.careerform.notification.domain.JobCategories;
import com.careerform.notification.domain.JobPosting;
import com.careerform.notification.service.JobPostingService;
import com.careerform.notification.service.PushSubscriptionService;
import com.careerform.notification.service.PushSubscriptionService.InvalidSubscription;
import com.careerform.notification.dto.response.CategoriesResponse;
import com.careerform.notification.dto.response.PostingsResponse;
import com.careerform.notification.dto.request.SubscriptionRequest;
import com.careerform.notification.dto.response.SubscriptionResponse;
import com.careerform.notification.dto.request.UnsubscribeRequest;
import com.careerform.notification.service.PushSubscriptionService.Registration;

/** 확장용 API. 토글이 꺼지면 bean이 없어 404가 되고 확장은 ENDPOINT_UNAVAILABLE로 처리한다. */
@RestController
@ConditionalOnProperty(prefix = "career-form.notification", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class NotificationController {
    private final VapidKeys keys;
    private final PushSubscriptionService subscriptions;
    private final JobPostingService postings;
    private final JobCategories categories;

    @GetMapping("/api/v1/notifications/vapid-public-key")
    public Map<String, String> publicKey() { return Map.of("publicKey", keys.publicKey()); }

    @PostMapping("/api/v1/notifications/subscriptions")
    public ResponseEntity<SubscriptionResponse> subscribe(@RequestBody SubscriptionRequest request) {
        if (request.keys() == null) { throw new InvalidSubscription("KEYS"); }
        Registration registration =
            subscriptions.register(request.endpoint(), request.keys().p256dh(), request.keys().auth(), request.roles());
        return ResponseEntity.status(registration.created() ? 201 : 200)
            .body(new SubscriptionResponse(registration.subscription().id(), registration.created()));
    }

    @PostMapping("/api/v1/notifications/subscriptions/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@RequestBody UnsubscribeRequest request) {
        subscriptions.unsubscribe(request.endpoint());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/notifications/postings")
    public PostingsResponse openPostings() { return new PostingsResponse(postings.open().stream().map(JobPosting::view).toList()); }

    @GetMapping("/api/v1/notifications/job-categories")
    public CategoriesResponse jobCategories() { return new CategoriesResponse(categories.version(), categories.categories()); }

    @ExceptionHandler(InvalidSubscription.class)
    public ResponseEntity<Map<String, String>> invalidSubscription() {
        return ResponseEntity.badRequest().body(Map.of("error", "INVALID_SUBSCRIPTION"));
    }
}
