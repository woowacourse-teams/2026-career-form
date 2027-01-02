package com.careerform.formanalysis.generic.field.domain.signature;

import java.util.Locale;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Site;

/**
 * 정책과 관측을 나누는 단위인 사이트. host 하나가 사이트 하나다.
 * 공고 주소(pathPattern)로 나누지 않으므로 한 회사의 공고들이 정책을 함께 쓴다.
 */
public record SiteKey(String host) {

    private static final String PREFIX = "site";
    private static final int ID_LENGTH = 32;

    public static SiteKey of(String host) {
        return new SiteKey(host.toLowerCase(Locale.ROOT));
    }

    public static SiteKey from(Site site) {
        return of(site.host());
    }

    /** host를 줄인 해시. 주소와 저장 문서의 id에 host 글자 대신 쓴다. */
    public String siteId() {
        return SignatureHash.hex(PREFIX, host).substring(0, ID_LENGTH);
    }

    public String link() {
        return "https://" + host;
    }
}
