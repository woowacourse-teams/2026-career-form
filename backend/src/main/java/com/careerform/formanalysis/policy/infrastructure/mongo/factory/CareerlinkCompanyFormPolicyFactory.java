package com.careerform.formanalysis.policy.infrastructure.mongo.factory;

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
import com.careerform.formanalysis.policy.domain.CareerlinkFormFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;

/** 커리어링크 지원서({@code *.careerlink.kr/jobs/apply}) 기본정보의 코드 안 정책. 저장하지 않는다. */
public final class CareerlinkCompanyFormPolicyFactory {
    private static final String COMPANY_KEY = "careerlink";
    private static final long VERSION = 1;
    private static final String NAME_PREFIX = "careerlink.personal.";
    private static final String ENGLISH_NAME = NAME_PREFIX + "englishName";

    private CareerlinkCompanyFormPolicyFactory() {
    }

    public static CompanyFormPolicy create(Predicate<String> isSupportedProfileKey) {
        FieldsFingerprint fields = new FieldsFingerprint(Set.of(CareerlinkFormFingerprint.PERSONAL_SECTION),
            List.of(new FieldStructure(ENGLISH_NAME, FormElement.INPUT, FormControl.TEXT)));
        return CompanyFormPolicy.create(COMPANY_KEY, VERSION, PreparationFingerprint.noActions(), fields, List.of(),
            personalRules(), isSupportedProfileKey);
    }

    private static List<FieldRule> personalRules() {
        return List.of(
            rule(ENGLISH_NAME, FormControl.TEXT, new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST)),
            rule(NAME_PREFIX + "hanjaName", FormControl.TEXT, new DerivedBinding(DerivedRecipe.HANJA_FULL_NAME)),
            rule(NAME_PREFIX + "birthDate", FormControl.TEXT, new DirectBinding("personal.personal.birthDate")),
            // 우편번호와 기본주소는 화면의 주소 검색이 채우고, 확장은 결과만 확인한다.
            rule(NAME_PREFIX + "postalCode", FormControl.TEXT, new DirectBinding("contact.contact.postalCode")),
            rule(NAME_PREFIX + "address", FormControl.TEXT, new DirectBinding("contact.contact.addressLine1")),
            rule(NAME_PREFIX + "addressDetail", FormControl.TEXT, new DirectBinding("contact.contact.addressLine2")),
            rule(NAME_PREFIX + "gender", FormControl.RADIO,
                new LookupBinding("personal.personal.gender", Map.of("남성", "남", "여성", "여"))),
            // 복무중은 화면에 같은 뜻의 버튼이 없어 고르지 않는다.
            rule(NAME_PREFIX + "militaryStatus", FormControl.RADIO,
                new LookupBinding("military.military.militaryStatus",
                    Map.of("군필", "군필", "미필", "미필", "면제", "면제", "비대상", "해당없음"))),
            rule(NAME_PREFIX + "militaryBranch", FormControl.TEXT, new LookupBinding("military.military.militaryBranch",
                Map.of("육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병", "전투경찰", "전경",
                    "의무경찰", "의경", "해양경찰", "해경", "의무소방", "의무소방"))),
            rule(NAME_PREFIX + "militaryRank", FormControl.TEXT, new LookupBinding("military.military.militaryRank",
                Map.of("이병", "이병", "일병", "일병", "상병", "상병", "병장", "병장"))),
            // 병과 목록은 회사마다 달라 화면에서 같은 뜻의 표기를 찾는다.
            rule(NAME_PREFIX + "militarySpecialty", FormControl.TEXT,
                new DirectBinding("military.military.militarySpecialty")),
            rule(NAME_PREFIX + "serviceStartDate", FormControl.TEXT,
                new DirectBinding("military.military.serviceStartDate")),
            rule(NAME_PREFIX + "serviceEndDate", FormControl.TEXT,
                new DirectBinding("military.military.serviceEndDate")),
            rule(NAME_PREFIX + "dischargeType", FormControl.TEXT, new LookupBinding("military.military.dischargeType",
                Map.of("만기전역", "만기제대", "만기제대", "만기제대", "의가사전역", "의가사제대", "의가사제대", "의가사제대",
                    "의병전역", "의병제대", "의병제대", "의병제대", "불명예전역", "불명예제대", "불명예제대", "불명예제대",
                    "소집해제", "소집해제", "기타", "기타"))),
            rule(NAME_PREFIX + "exemptionReason", FormControl.TEXT,
                new DirectBinding("military.military.exemptionReason")),
            rule(NAME_PREFIX + "nationality", FormControl.TEXT, new DirectBinding("personal.personal.nationality")),
            // 고른 뒤 화면에는 국가번호만 남아 국가 이름으로는 확인할 수 없다.
            rule(NAME_PREFIX + "emergencyCountryCode", FormControl.TEXT,
                new LookupBinding("contact.contact.residenceCountry", Map.of("대한민국", "+82", "한국", "+82"))),
            rule(NAME_PREFIX + "emergencyPhone", FormControl.TEXT,
                new DirectBinding("contact.contact.emergencyPhoneNumber")),
            rule(NAME_PREFIX + "desiredSalary", FormControl.TEXT,
                new DirectBinding("compensation.compensation.desiredSalary")),
            rule(NAME_PREFIX + "previousSalary", FormControl.TEXT,
                new DirectBinding("compensation.compensation.previousSalary")),
            // 비대상은 누르지 않은 카드와 같은 뜻이다.
            rule(NAME_PREFIX + "disability", FormControl.RADIO,
                new LookupBinding("disability.disability.disabilityStatus", Map.of("대상", "대상", "비대상", "비대상"))),
            rule(NAME_PREFIX + "disabilityGrade", FormControl.TEXT,
                new LookupBinding("disability.disability.disabilityGrade", Map.of("중증", "중증", "경증", "경증"))),
            rule(NAME_PREFIX + "disabilityType", FormControl.TEXT,
                new DirectBinding("disability.disability.disabilityType")),
            rule(NAME_PREFIX + "disabilityNumber", FormControl.TEXT,
                new DirectBinding("disability.disability.disabilityRegistrationNumber")),
            rule(NAME_PREFIX + "veteran", FormControl.RADIO,
                new LookupBinding("veteran.veteran.veteranStatus", Map.of("대상", "대상", "비대상", "비대상"))),
            rule(NAME_PREFIX + "veteranRelation", FormControl.TEXT,
                new DirectBinding("veteran.veteran.veteranRelation")),
            rule(NAME_PREFIX + "veteranNumber", FormControl.TEXT,
                new DirectBinding("veteran.veteran.veteranNumber")));
    }

    private static FieldRule rule(String name, FormControl control, ValueBinding binding) {
        return new FieldRule(name, FormElement.INPUT, control, binding, false, name);
    }
}
