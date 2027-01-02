package com.careerform.formanalysis.generic.field.domain.signature;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Site;

@DisplayName("사이트 키")
class SiteKeyTest {

    @Test
    @DisplayName("host가 같으면 공고 주소가 달라도 같은 사이트다")
    void pathPatternDoesNotSplitSite() {
        SiteKey first = SiteKey.from(new Site("careers.example.test", "/o/1/apply"));
        SiteKey second = SiteKey.from(new Site("careers.example.test", "/o/2/apply"));

        assertThat(first).isEqualTo(second);
        assertThat(first.siteId()).isEqualTo(second.siteId());
    }

    @Test
    @DisplayName("host의 대소문자는 가리지 않는다")
    void hostCaseIsIgnored() {
        assertThat(SiteKey.of("Careers.Example.TEST")).isEqualTo(SiteKey.of("careers.example.test"));
        assertThat(SiteKey.of("Careers.Example.TEST").host()).isEqualTo("careers.example.test");
    }

    @Test
    @DisplayName("host가 다르면 다른 사이트다")
    void differentHostIsDifferentSite() {
        assertThat(SiteKey.of("a.example.test").siteId()).isNotEqualTo(SiteKey.of("b.example.test").siteId());
        assertThat(SiteKey.of("a.example.test:8443").siteId()).isNotEqualTo(SiteKey.of("a.example.test").siteId());
    }

    @Test
    @DisplayName("사이트 id는 host를 줄인 32자 해시이고 host 글자를 담지 않는다")
    void siteIdIsHashOfHost() {
        String siteId = SiteKey.of("careers.example.test").siteId();

        assertThat(siteId).matches("[0-9a-f]{32}");
        assertThat(siteId).doesNotContain("careers");
    }

    @Test
    @DisplayName("링크는 https와 host로 만든다")
    void linkIsHttpsHost() {
        assertThat(SiteKey.of("careers.example.test").link()).isEqualTo("https://careers.example.test");
    }
}
