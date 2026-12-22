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
            rule(NAME_PREFIX + "addressDetail", FormControl.TEXT, new DirectBinding("contact.contact.addressLine2")),
            rule(NAME_PREFIX + "gender", FormControl.RADIO,
                new LookupBinding("personal.personal.gender", Map.of("남성", "남", "여성", "여"))),
            // 복무중은 화면에 같은 뜻의 버튼이 없어 고르지 않는다.
            rule(NAME_PREFIX + "militaryStatus", FormControl.RADIO,
                new LookupBinding("military.military.militaryStatus",
                    Map.of("군필", "군필", "미필", "미필", "면제", "면제", "비대상", "해당없음"))));
    }

    private static FieldRule rule(String name, FormControl control, ValueBinding binding) {
        return new FieldRule(name, FormElement.INPUT, control, binding, false, name);
    }
}
