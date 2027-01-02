package com.careerform.quality.service.review;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.quality.client.QualityDiscord.Result;
import com.careerform.quality.client.QualityDiscord.Sender;
import com.careerform.quality.client.QualityDiscord.Status;
import com.careerform.quality.domain.review.NotifiedMark;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SiteWaiting;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/**
 * 검토 대기를 Discord로 알린다. 아직 알리지 않은 검토 대기 사이트가 하나라도 있으면 메시지 하나를 보내고,
 * 성공하면 그 사이트들에 전송 전에 읽은 사이트 세대와 결정 버전을 알린 표시로 적는다.
 * 메시지에는 고정 문구, 검토 대기 중인 전체 사이트 수, 검토 페이지 링크만 넣는다.
 */
public final class ReviewNotifier {

    private static final Logger log = LoggerFactory.getLogger(ReviewNotifier.class);
    /** 관리 주소는 `/quality/`로 끝나는 주소여야 그 아래 검토 페이지 링크를 만들 수 있다. */
    private static final Pattern MANAGEMENT_URL = Pattern.compile("https?://[A-Za-z0-9.-]+(?::[0-9]+)?/quality/");
    private static final int MAX_URL_LENGTH = 300;
    private static final String REVIEW_PAGE = "review/";
    /** 관측 쓰기와 겹쳐 어긋났을 때 다시 읽어 쓰는 횟수. */
    private static final int WRITE_ATTEMPTS = 5;

    private final ReviewStore store;
    private final PolicyCopy copy;
    private final ReviewSheets sheets;
    private final Optional<Sender> sender;
    private final String reviewPageUrl;

    /**
     * @param sender Discord 전송기. 스위치가 꺼져 있거나 웹훅이 없으면 비어 있고, 그때는 알림 없이 나머지가 돈다
     * @param managementUrl quality 관리 주소
     */
    public ReviewNotifier(
        ReviewStore store,
        PolicyCopy copy,
        ReviewSheets sheets,
        Optional<Sender> sender,
        String managementUrl
    ) {
        if (sender.isPresent() && !linkable(managementUrl)) {
            throw new IllegalArgumentException("관리 주소로 검토 페이지 링크를 만들 수 없습니다");
        }
        this.store = store;
        this.copy = copy;
        this.sheets = sheets;
        this.sender = sender;
        this.reviewPageUrl = managementUrl + REVIEW_PAGE;
    }

    /**
     * 정책 사본을 한 번도 올리지 못한 동안에는 알리지 않는다. 정책이 정한 칸이 결정 없는 칸으로 보여 거짓 알림이 된다.
     */
    public void notifyWaiting() {
        if (sender.isEmpty() || !copy.loaded()) {
            return;
        }
        List<SiteWaiting> waiting = sheets.waiting();
        List<SiteWaiting> unnotified = waiting.stream().filter(site -> !site.notified()).toList();
        if (unnotified.isEmpty()) {
            return;
        }
        Result result = sender.get().send(message(waiting.size()));
        // 성공을 확인하지 못하면 표시하지 않고 다음 차례에 다시 보낸다. 같은 알림이 두 번 갈 수는 있다.
        if (result.status() != Status.SENT) {
            log.warn("REVIEW_NOTIFY_NOT_SENT status={}", result.status());
            return;
        }
        unnotified.forEach(this::mark);
    }

    private String message(int waitingSites) {
        return "범용 칸 매칭 결과를 검토할 사이트가 " + waitingSites + "곳 있습니다.\n" + reviewPageUrl;
    }

    /**
     * 전송 전에 읽은 값을 적는다. 전송하는 사이 확인이나 감시로 결정 버전이 올랐으면 지금 값과 달라 다음 차례가 다시 알린다.
     * 그사이 지운 사이트에는 적지 않는다.
     */
    private void mark(SiteWaiting site) {
        NotifiedMark mark = site.mark();
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            Optional<SiteObservation> observation = store.activeObservation(site.site().siteId())
                .filter(found -> found.generation() == mark.generation());
            if (observation.isEmpty()) {
                return;
            }
            if (store.replace(observation.get(), observation.get().marked(mark), Durability.JOURNALED)) {
                return;
            }
        }
        log.warn("REVIEW_NOTIFIED_MARK_DROPPED attempts={}", WRITE_ATTEMPTS);
    }

    private static boolean linkable(String managementUrl) {
        if (managementUrl == null) {
            return false;
        }
        if (managementUrl.length() > MAX_URL_LENGTH) {
            return false;
        }
        return MANAGEMENT_URL.matcher(managementUrl).matches();
    }
}
