package com.careerform.formanalysis.policy.infrastructure.mongo.factory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;
import com.careerform.formanalysis.policy.domain.SamsungFormFingerprint;

/**
 * 삼성 채용 지원서({@code www.samsungcareers.com/resume/modify}) 기본정보·학력사항·경력사항(병역)의 코드 안 정책.
 * 저장하지 않는다.
 */
public final class SamsungCompanyFormPolicyFactory {
    private static final String COMPANY_KEY = "samsung";
    private static final long VERSION = 1;
    private static final String NAME_PREFIX = "samsung.basic.";
    private static final String FAMILY_NAME = NAME_PREFIX + "familyName";
    private static final String EDUCATION_PREFIX = "samsung.education.";
    private static final String CAREER_PREFIX = "samsung.career.";
    private static final String MILITARY = "military.military.";

    private SamsungCompanyFormPolicyFactory() {
    }

    public static CompanyFormPolicy create(Predicate<String> isSupportedProfileKey) {
        FieldsFingerprint fields = new FieldsFingerprint(Set.of(SamsungFormFingerprint.BASIC_SECTION),
            List.of(new FieldStructure(FAMILY_NAME, FormElement.INPUT, FormControl.TEXT)));
        List<FieldRule> rules = new ArrayList<FieldRule>(basicRules());
        rules.addAll(educationRules());
        rules.addAll(careerRules());
        return CompanyFormPolicy.create(COMPANY_KEY, VERSION, PreparationFingerprint.noActions(), fields, List.of(),
            rules, isSupportedProfileKey);
    }

    private static List<FieldRule> basicRules() {
        return List.of(
            rule(FAMILY_NAME, new DirectBinding("personal.personal.koreanFamilyName")),
            rule(NAME_PREFIX + "givenName", new DirectBinding("personal.personal.koreanGivenName")),
            rule(NAME_PREFIX + "englishFamilyName", new DirectBinding("personal.personal.englishFamilyName")),
            rule(NAME_PREFIX + "englishGivenName", new DirectBinding("personal.personal.englishGivenName")),
            // 참이면 기업체인력, 거짓이면 학생이다. 현재 신분은 확장이 프로필에서 정한다.
            rule(NAME_PREFIX + "occupation",
                new DerivedBinding(DerivedRecipe.CURRENT_OCCUPATION_STATUS, null, "기업체인력", "학생")),
            rule(NAME_PREFIX + "disability",
                new LookupBinding("disability.disability.disabilityType", disabilityTypes())),
            rule(NAME_PREFIX + "disabilityGrade", new LookupBinding("disability.disability.disabilityGrade",
                Map.of("중증", "심한 장애", "경증", "심하지 않은 장애"))),
            rule(NAME_PREFIX + "veteran", new LookupBinding("veteran.veteran.veteranType", veteranTypes())),
            rule(NAME_PREFIX + "veteranNumber", new DirectBinding("veteran.veteran.veteranNumber")),
            // 우편번호와 기본주소는 화면의 주소 검색이 채우고, 확장은 결과만 확인한다.
            rule(NAME_PREFIX + "postalCode", new DirectBinding("contact.contact.postalCode")),
            rule(NAME_PREFIX + "address", new DirectBinding("contact.contact.addressLine1")),
            rule(NAME_PREFIX + "addressDetail", new DirectBinding("contact.contact.addressLine2")),
            // 국가는 확장이 한국 휴대폰 번호에서 정한다.
            rule(NAME_PREFIX + "phoneCountry", new DirectBinding("contact.contact.phoneNumber")),
            rule(NAME_PREFIX + "phone", new DirectBinding("contact.contact.phoneNumber")));
    }

    private static List<FieldRule> educationRules() {
        String highSchool = "education.highSchool.";
        return List.of(
            // 석박사통합은 화면이 석사와 박사로 나눠 받아 어느 쪽인지 정할 수 없으므로 고르지 않는다.
            rule(EDUCATION_PREFIX + "finalEducation", new LookupBinding("education.university.latestEducationType",
                Map.of("고등학교", "고등학교", "전문대학(전문학사)", "전문학사", "대학(학사)", "학사",
                    "대학원(석사)", "석사", "대학원(박사)", "박사"))),
            rule(EDUCATION_PREFIX + "highSchool", new DirectBinding(highSchool + "schoolName")),
            // 재학중·휴학은 화면에 같은 뜻의 선택지가 없어 고르지 않는다. 검정고시는 확장이 학업과정으로 찾는다.
            rule(EDUCATION_PREFIX + "highSchoolGraduation", new LookupBinding(highSchool + "completionStatus",
                Map.of("졸업", "졸업", "졸업예정", "졸업 예정", "수료", "수료", "중퇴", "중퇴",
                    "대입 검정고시", "검정고시"))),
            rule(EDUCATION_PREFIX + "highSchoolStart",
                new DerivedBinding(DerivedRecipe.YEAR_MONTH, highSchool + "startDate")),
            rule(EDUCATION_PREFIX + "highSchoolEnd",
                new DerivedBinding(DerivedRecipe.YEAR_MONTH, highSchool + "endDate")),
            rule(EDUCATION_PREFIX + "detailMajor", new DirectBinding("education.graduateSchool.researchField")),
            rule(EDUCATION_PREFIX + "thesisTitle", new DirectBinding("education.graduateSchool.thesisTitle")));
    }

    private static List<FieldRule> careerRules() {
        String served = "복무완료(병역필)/복무중(완료예정)";
        return List.of(
            rule(CAREER_PREFIX + "militaryStatus", new LookupBinding(MILITARY + "militaryStatus",
                Map.of("군필", served, "복무중", served, "미필", "미필", "비대상", "비대상", "면제", "면제"))),
            rule(CAREER_PREFIX + "dischargeType", new LookupBinding(MILITARY + "dischargeType", dischargeTypes())),
            // 해양경찰은 화면에 선택지가 없어 고르지 않는다.
            rule(CAREER_PREFIX + "militaryBranch", new LookupBinding(MILITARY + "militaryBranch", Map.of(
                "육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병", "전투경찰", "전경",
                "의무경찰", "의경", "의무소방", "의무소방"))),
            rule(CAREER_PREFIX + "militaryRank", new LookupBinding(MILITARY + "militaryRank",
                Map.of("이병", "이병", "일병", "일병", "상병", "상병", "병장", "병장"))),
            rule(CAREER_PREFIX + "serviceStart", new DirectBinding(MILITARY + "serviceStartDate")),
            rule(CAREER_PREFIX + "serviceEnd", new DirectBinding(MILITARY + "serviceEndDate")),
            rule(CAREER_PREFIX + "exemptionReason", new DirectBinding(MILITARY + "exemptionReason")));
    }

    /**
     * 화면의 전역 구분 목록. 확장은 전역 유형이 비면 병역 여부를 이 표에서 찾으므로 복무중만 더한다.
     * "전역"으로 끝나는 키는 두지 않는다. 확장은 표에 그런 키가 없을 때만 "만기전역"을 "만기제대"로 바꾼다.
     */
    private static Map<String, String> dischargeTypes() {
        return Map.ofEntries(
            Map.entry("만기제대", "만기제대"), Map.entry("명예제대", "명예제대"), Map.entry("불명예제대", "불명예제대"),
            Map.entry("상이제대", "상이제대"), Map.entry("의가사제대", "의가사제대"), Map.entry("의병제대", "의병제대"),
            Map.entry("부선망제대", "부선망제대"), Map.entry("소집해제", "소집해제"), Map.entry("예편", "예편"),
            Map.entry("공익근무소집해제", "공익근무소집해제"), Map.entry("방위소집해제", "방위소집해제"),
            Map.entry("복무중", "군복무중"));
    }

    /**
     * 화면의 장애 구분 목록. 확장은 장애 유형이 비면 장애 여부를 이 표에서 찾으므로 비대상을 해당없음으로 둔다.
     * 다른 회사 정책에서 같은 유형으로 다루는 표기(그리팅, 에이치닷, 현대)도 받는다.
     */
    private static Map<String, String> disabilityTypes() {
        return Map.ofEntries(
            Map.entry("해당없음", "해당없음"), Map.entry("지체장애", "지체장애"), Map.entry("뇌병변장애", "뇌병변장애"),
            Map.entry("시각장애", "시각장애"), Map.entry("청각장애", "청각장애"), Map.entry("언어장애", "언어장애"),
            Map.entry("지적장애", "지적장애"), Map.entry("정신장애", "정신장애"), Map.entry("자폐성장애", "자폐성장애"),
            Map.entry("신장장애", "신장장애"), Map.entry("심장장애", "심장장애"), Map.entry("호흡기장애", "호흡기장애"),
            Map.entry("간장애", "간장애"), Map.entry("안면장애", "안면장애"), Map.entry("장루/요루장애", "장루/요루장애"),
            Map.entry("뇌전증장애", "뇌전증장애"), Map.entry("췌장장애", "췌장장애"),
            Map.entry("상이 국가유공자", "상이 국가유공자"), Map.entry("중증환자(지병)", "중증환자(지병)"),
            Map.entry("기타장애", "기타장애"),
            Map.entry("뇌전증장애(간질장애)", "뇌전증장애"), Map.entry("지적장애(정신박약/정신지체)", "지적장애"),
            Map.entry("자폐성장애(발달장애)", "자폐성장애"), Map.entry("안면변형장애", "안면장애"),
            Map.entry("장루・요루장애", "장루/요루장애"), Map.entry("장루·요루장애", "장루/요루장애"),
            Map.entry("장루요루장애", "장루/요루장애"),
            Map.entry("기타", "기타장애"),
            Map.entry("비대상", "해당없음"));
    }

    /**
     * 화면의 보훈 구분 목록. "(분류)"로 끝나는 항목은 묶음 제목이라 사람이 해당할 수 없어 뺀다.
     * 확장은 보훈 유형이 비면 보훈 여부를 이 표에서 찾으므로 비대상을 해당없음으로 둔다.
     */
    private static Map<String, String> veteranTypes() {
        return Map.ofEntries(
            Map.entry("순국선열", "순국선열"), Map.entry("애국지사", "애국지사"), Map.entry("전몰군경", "전몰군경"),
            Map.entry("전상군경", "전상군경"), Map.entry("순직군경", "순직군경"), Map.entry("공상군경", "공상군경"),
            Map.entry("무공수훈자", "무공수훈자"), Map.entry("보훈수훈자", "보훈수훈자"),
            Map.entry("6.25참전 재일학도의용군인", "6.25참전 재일학도의용군인"),
            Map.entry("4.19혁명 사망자", "4.19혁명 사망자"), Map.entry("4.19혁명 부상자", "4.19혁명 부상자"),
            Map.entry("4.19혁명 공로자", "4.19혁명 공로자"), Map.entry("순직공무원", "순직공무원"),
            Map.entry("공상공무원", "공상공무원"),
            Map.entry("국가사회발전 특별공로 순직자.상이자", "국가사회발전 특별공로 순직자.상이자"),
            Map.entry("광주민주유공자", "광주민주유공자"),
            Map.entry("광주민주화운동 사망자 또는 행방불명자", "광주민주화운동 사망자 또는 행방불명자"),
            Map.entry("광주민주화운동 부상자", "광주민주화운동 부상자"),
            Map.entry("기타 광주민주화운동희생자", "기타 광주민주화운동희생자"), Map.entry("참전유공자", "참전유공자"),
            Map.entry("월남전참전", "월남전참전"), Map.entry("국내전방근무", "국내전방근무"),
            Map.entry("고엽제후유증2세환자", "고엽제후유증2세환자"), Map.entry("유족", "유족"),
            Map.entry("제대군인", "제대군인"), Map.entry("특별공로상이자및특별공로자", "특별공로상이자및특별공로자"),
            Map.entry("특별공로순직자", "특별공로순직자"), Map.entry("재해부상군경", "재해부상군경"),
            Map.entry("특수임무유공자", "특수임무유공자"),
            Map.entry("비대상", "해당없음"));
    }

    private static FieldRule rule(String name, ValueBinding binding) {
        return new FieldRule(name, FormElement.INPUT, FormControl.TEXT, binding, false, name);
    }
}
