package com.careerform.formanalysis.policy.infrastructure.mongo.factory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionKind;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;

/**
 * 롯데그룹 통합 채용 지원서({@code recruit.lotte.co.kr/apply/write/*})의 코드 안 정책. 저장하지 않는다.
 * 선택지 라벨은 화면에서 확인한 목록이며 정확히 같은 라벨만 고른다.
 */
public final class LotteCompanyFormPolicyFactory {
    private static final String COMPANY_KEY = "lotte";
    private static final long VERSION = 1;
    private static final String PERSONAL_SECTION = "lotte-personal";
    private static final String HISTORY_SECTION = "lotte-history";
    private static final String UNIVERSITY_ADD = "lotte.university.add";
    private static final List<String> ASIA_NATIONS = List.of("그루지아", "네팔", "대만", "대한민국", "라오스", "레바논",
        "말레이시아", "몰디브", "몽골", "미얀마", "바레인", "방글라데시", "베트남", "부탄", "북한", "브루나이", "사우디아라비아",
        "스리랑카", "시리아", "싱가포르", "아랍에미리트", "아르메니아", "아제르바이잔", "아프가니스탄", "예멘", "오만", "요르단",
        "우즈베키스탄", "이라크", "이란", "이스라엘", "인도", "인도네시아", "일본", "중국", "카자흐스탄", "카타르", "캄보디아",
        "쿠웨이트", "키르기스스탄", "키프로스", "타지키스탄", "태국", "터키", "투르크메니스탄", "파키스탄", "필리핀", "홍콩",
        "마카오");
    private static final List<String> MILITARY_SPECIALTIES = List.of("간호", "갑판", "경리", "공병", "관제", "군악",
        "기갑", "기관", "기술", "레이다", "법무", "병기", "병참", "보급", "보병", "보안", "부관(행정)", "수송", "시설", "암호",
        "의무", "의정", "일반", "전문", "전투", "정보", "정비", "정훈", "조종", "취사", "치의", "통신", "포병", "항공", "행정",
        "헌병", "화학", "기타");

    private LotteCompanyFormPolicyFactory() {
    }

    public static CompanyFormPolicy create(Predicate<String> isSupportedProfileKey) {
        List<FieldRule> rules = personalRules();
        PreparationFingerprint preparation = new PreparationFingerprint(Set.of(HISTORY_SECTION),
            List.of(new ActionStructure(UNIVERSITY_ADD, PreparationAnalysisRequest.FormElement.BUTTON,
                PreparationAnalysisRequest.FormControl.BUTTON)));
        FieldsFingerprint fields = new FieldsFingerprint(Set.of(PERSONAL_SECTION),
            List.of(new FieldStructure(personal("englishName"), FormElement.INPUT, FormControl.TEXT)), false);
        List<ActionRule> actions = List.of(new ActionRule(UNIVERSITY_ADD, ActionKind.ADD, null));
        return CompanyFormPolicy.create(COMPANY_KEY, VERSION, preparation, fields, actions, rules,
            isSupportedProfileKey);
    }

    private static List<FieldRule> personalRules() {
        ArrayList<FieldRule> rules = new ArrayList<FieldRule>();
        rules.add(rule(personal("englishName"), FormControl.TEXT,
            new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST)));
        rules.add(rule(personal("nationality"), FormControl.SELECT,
            new LookupBinding("personal.personal.nationality", identity(ASIA_NATIONS))));
        // 가점 비율(5%·10%)은 프로필에 없어 비대상만 고른다.
        rules.add(rule(personal("veteranRate"), FormControl.RADIO,
            new LookupBinding("veteran.veteran.veteranStatus", Map.of("비대상", "비대상"))));
        rules.add(rule(personal("disability"), FormControl.RADIO,
            new DerivedBinding(DerivedRecipe.BOOLEAN_YN, "disability.disability.disabilityStatus", "대상", "비대상")));
        // 화면의 병역여부는 복무 형태별 선택지다. 면제·미필은 복무 형태가 없어 고르지 않는다.
        rules.add(rule(personal("militaryType"), FormControl.SELECT, new LookupBinding("military.military.militaryType",
            Map.of("현역병", "사병(전역(예정))", "상근예비역", "사병(전역(예정))",
                "공익근무요원", "공익근무요원(전역(예정))",
                "전문연구요원", "병역특례(전역(예정))", "산업기능요원", "병역특례(전역(예정))"))));
        rules.add(rule(personal("militaryBranch"), FormControl.SELECT, new LookupBinding(
            "military.military.militaryBranch", Map.of("육군", "육군", "해군", "해군", "공군", "공군",
                "해병대", "해병", "의무경찰", "의경", "의무소방", "의무소방"))));
        rules.add(rule(personal("militarySpecialty"), FormControl.SELECT,
            new LookupBinding("military.military.militarySpecialty", identity(MILITARY_SPECIALTIES))));
        rules.add(rule(personal("militaryRank"), FormControl.SELECT,
            new LookupBinding("military.military.militaryRank", identity(List.of("이병", "일병", "상병", "병장")))));
        rules.add(rule(personal("serviceStartDate"), FormControl.TEXT,
            new DirectBinding("military.military.serviceStartDate")));
        rules.add(rule(personal("serviceEndDate"), FormControl.TEXT,
            new DirectBinding("military.military.serviceEndDate")));
        return rules;
    }

    private static String personal(String key) {
        return "lotte.personal." + key;
    }

    private static Map<String, String> identity(List<String> labels) {
        return labels.stream().collect(Collectors.toUnmodifiableMap(label -> label, label -> label));
    }

    private static FieldRule rule(String name, FormControl control, ValueBinding binding) {
        FormElement element = control == FormControl.SELECT ? FormElement.SELECT : FormElement.INPUT;
        return new FieldRule(name, element, control, binding, false, name);
    }
}
