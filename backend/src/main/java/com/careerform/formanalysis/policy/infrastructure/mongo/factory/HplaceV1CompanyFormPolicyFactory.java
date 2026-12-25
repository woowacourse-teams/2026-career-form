package com.careerform.formanalysis.policy.infrastructure.mongo.factory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Predicate;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionKind;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.HplaceFormFingerprint;

/**
 * In-code policy for the Hplace v1 applicant app resume form: step 1 (section {@code hplace-v1-basic}),
 * step 2 education and career cards (section {@code hplace-v1-history}) and step 3 자격증 and 외국어활용능력 rows
 * (section {@code hplace-v1-extra}). It is never stored, so the
 * versioned MRS2 documents (v3, v4) and their active-version pointer stay untouched.
 * Choices shared with MRS2 reuse the MRS2 bindings.
 */
public final class HplaceV1CompanyFormPolicyFactory {

    static final long VERSION = 1;
    private static final Map<String, String> DAY_OR_NIGHT = Map.of("attendance:day", "주간", "attendance:night", "야간");

    private HplaceV1CompanyFormPolicyFactory() {
    }

    public static CompanyFormPolicy create(Predicate<String> isSupportedProfileKey) {
        List<FieldRule> mrs2 = HplaceCompanyFormPolicyFactory.create().fieldRules();
        ArrayList<FieldRule> rules = new ArrayList<FieldRule>();
        rules.add(rule("englishName.familyFirst", FormControl.TEXT, new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST)));
        for (String key : List.of("birthday", "emergencyPhone", "serviceStartDate", "serviceEndDate", "exemptionReason",
            "veteranNumber")) {
            rules.add(rule(key, FormControl.TEXT, mrs2Binding(mrs2, key)));
        }
        rules.add(rule("militarySpecialty", FormControl.TEXT, new DirectBinding("military.military.militarySpecialty")));
        rules.add(rule("disabilityRegistrationNumber", FormControl.TEXT,
            new DirectBinding("disability.disability.disabilityRegistrationNumber")));
        // Current address: the extension writes the three page inputs only through the site's address dialog.
        // Same profile keys as the MRS2 current-address triplet.
        rules.add(rule("postalCode", FormControl.TEXT, new DirectBinding("contact.contact.postalCode")));
        rules.add(rule("addressLine1", FormControl.TEXT, new DirectBinding("contact.contact.addressLine1")));
        rules.add(rule("addressLine2", FormControl.TEXT, new DirectBinding("contact.contact.addressLine2")));
        for (String key : List.of("desiredSalary", "previousSalary", "desiredPosition")) {
            rules.add(rule(key, FormControl.TEXT, new DirectBinding("compensation.compensation." + key)));
        }
        for (String key : List.of("gender", "militaryStatus", "disabilityStatus", "veteranStatus")) {
            rules.add(rule(key, FormControl.RADIO, mrs2Binding(mrs2, key)));
        }
        for (String key : List.of("militaryRank", "dischargeType", "disabilityGrade", "disabilityType", "nationality")) {
            rules.add(rule(key, FormControl.SELECT, mrs2Binding(mrs2, key)));
        }
        rules.add(rule("militaryBranch", FormControl.SELECT, new LookupBinding("military.military.militaryBranch", Map.of(
            "육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병", "전투경찰", "전경",
            "해양경찰", "해경", "의무경찰", "의경", "의무소방", "의무소방"))));
        rules.add(rule("veteranRelation", FormControl.SELECT, new LookupBinding("veteran.veteran.veteranRelation",
            HplaceCompanyFormPolicyFactory.identity("부", "모", "조부", "조모", "외조부", "외조모", "형제", "자매", "남매", "배우자", "자녀"))));
        rules.addAll(historyRules());
        rules.addAll(extraRules());
        List<FieldStructure> structures =
            rules.stream().map(rule -> new FieldStructure(rule.structuralName(), rule.element(), rule.control())).toList();
        // Step 1 accepts no action and step 2 accepts any subset of the add actions, including none: the Hplace
        // fingerprint enforces both. The structures below only feed the action resolver lookup.
        PreparationFingerprint preparation = new PreparationFingerprint(
            Set.of(HplaceFormFingerprint.V1_HISTORY_SECTION, HplaceFormFingerprint.V1_EXTRA_SECTION),
            List.of(button(HplaceFormFingerprint.V1_HISTORY_CARD_ADDS), button(HplaceFormFingerprint.V1_ATTACHMENT_ADDS),
                button(HplaceFormFingerprint.V1_EXTRA_ADDS)),
            List.of(button(HplaceFormFingerprint.V1_HISTORY_MAJOR_ADDS)));
        ArrayList<ActionRule> actions = new ArrayList<ActionRule>();
        for (String name : HplaceFormFingerprint.V1_HISTORY_CARD_ADDS) actions.add(new ActionRule(name, ActionKind.ADD, null));
        for (String name : HplaceFormFingerprint.V1_HISTORY_MAJOR_ADDS) actions.add(new ActionRule(name, ActionKind.ADD, null));
        for (String name : HplaceFormFingerprint.V1_ATTACHMENT_ADDS) actions.add(new ActionRule(name, ActionKind.ADD, null));
        for (String name : HplaceFormFingerprint.V1_EXTRA_ADDS) actions.add(new ActionRule(name, ActionKind.ADD, null));
        return CompanyFormPolicy.create("hplace", VERSION, preparation,
            new FieldsFingerprint(Set.of(HplaceFormFingerprint.V1_SECTION, HplaceFormFingerprint.V1_HISTORY_SECTION,
                HplaceFormFingerprint.V1_EXTRA_SECTION), structures),
            actions, rules, isSupportedProfileKey);
    }

    /** One rule per allowed history name; the binding depends only on the group and the field. */
    private static List<FieldRule> historyRules() {
        Map<String, ValueBinding> bindings = historyBindings();
        ArrayList<FieldRule> rules = new ArrayList<FieldRule>();
        HplaceFormFingerprint.V1_HISTORY_TEMPLATES.forEach((group, templates) -> {
            for (int i = 0; i < HplaceFormFingerprint.historyCards(group); i++) {
                for (Entry<String, FormControl> template : templates.entrySet()) {
                    ValueBinding binding = bindings.get(group + "." + template.getKey());
                    if (binding == null) throw new IllegalStateException("Missing Hplace v1 history binding");
                    rules.add(rule(group + "." + i + "." + template.getKey(), template.getValue(), binding));
                }
            }
        });
        return rules;
    }

    private static Map<String, ValueBinding> historyBindings() {
        List<FieldRule> mrs2 = HplaceCompanyFormPolicyFactory.createNative().fieldRules();
        LinkedHashMap<String, String> regions = new LinkedHashMap<String, String>();
        String[][] pairs = {{"seoul", "서울"}, {"busan", "부산"}, {"daegu", "대구"}, {"incheon", "인천"}, {"gwangju", "광주"},
            {"daejeon", "대전"}, {"ulsan", "울산"}, {"sejong", "세종"}, {"gyeonggi", "경기"}, {"gangwon", "강원"},
            {"chungbuk", "충북"}, {"chungnam", "충남"}, {"jeonbuk", "전북"}, {"jeonnam", "전남"}, {"gyeongbuk", "경북"},
            {"gyeongnam", "경남"}, {"jeju", "제주"}};
        // The frontend hands the LOOKUP the region label (a stored code is normalized to it first);
        // the stored code is kept as a key too. 해외 has no page option.
        for (String[] pair : pairs) {
            regions.put("region:" + pair[0], pair[1]);
            regions.put(pair[1], pair[1]);
        }
        LinkedHashMap<String, ValueBinding> bindings = new LinkedHashMap<String, ValueBinding>();
        bindings.put("highschool.graduationTypeCode", nativeBinding(mrs2, "highschool.graduationTypeCode"));
        bindings.put("highschool.academyName", new DirectBinding("education.highSchool.schoolName"));
        bindings.put("highschool.locationCode", new LookupBinding("education.highSchool.schoolRegion", regions));
        bindings.put("highschool.dayOrNight", new LookupBinding("education.highSchool.attendanceType", DAY_OR_NIGHT));
        bindings.put("highschool.entranceDate", new DirectBinding("education.highSchool.startDate"));
        bindings.put("highschool.graduationDate", new DirectBinding("education.highSchool.endDate"));
        for (String group : List.of("college", "graduateSchool")) {
            String profile = "college".equals(group) ? "education.university." : "education.graduateSchool.";
            bindings.put(group + ".academyName", new DirectBinding(profile + "schoolName"));
            bindings.put(group + ".campusType", new DirectBinding(profile + "schoolName"));
            bindings.put(group + ".locationCode", new LookupBinding(profile + "schoolRegion", regions));
            bindings.put(group + ".entranceDate", new DirectBinding(profile + "startDate"));
            bindings.put(group + ".graduationDate", new DirectBinding(profile + "endDate"));
            bindings.put(group + ".graduationTypeCode", nativeBinding(mrs2, group + ".graduationTypeCode"));
            bindings.put(group + ".score", new DirectBinding(profile + "gpaScore"));
            bindings.put(group + ".perfectScore", nativeBinding(mrs2, group + ".perfectScore"));
            bindings.put(group + ".major0.majorName", new DirectBinding(profile + "majorName"));
            // 프로필의 계열은 화면의 세부 계열보다 넓다. 뜻이 하나로 정해지는 기타만 고른다.
            bindings.put(group + ".major0.majorCategoryCode",
                new LookupBinding(profile + "majorField", Map.of("기타", "기타")));
            bindings.put(group + ".major0.dayOrNight", new LookupBinding(profile + "attendanceType", DAY_OR_NIGHT));
            for (int major = 1; major <= HplaceFormFingerprint.V1_HISTORY_ADDITIONAL_MAJORS; major++) {
                String row = group + ".major" + major;
                for (String key : List.of("majorName", "majorTypeCode", "majorCategoryCode")) {
                    bindings.put(row + "." + key, nativeBinding(mrs2, row + "." + key));
                }
                bindings.put(row + ".dayOrNight", new LookupBinding(profile + "attendanceType", DAY_OR_NIGHT));
            }
        }
        bindings.put("college.degreeTypeCode", new LookupBinding("education.university.degreeLevel",
            HplaceCompanyFormPolicyFactory.identity("학사", "전문학사")));
        bindings.put("college.entranceTypeCode", nativeBinding(mrs2, "college.entranceTypeCode"));
        bindings.put("graduateSchool.degreeTypeCode", new LookupBinding("education.graduateSchool.degreeLevel",
            HplaceCompanyFormPolicyFactory.identity("석사", "박사")));
        // 프로필의 대학원 입학구분은 직접 쓰는 칸이라 같은 뜻의 다른 표기도 잇는다.
        bindings.put("graduateSchool.entranceTypeCode", new LookupBinding("education.graduateSchool.admissionType",
            Map.of("입학", "입학", "신입학", "입학", "편입", "편입", "편입학", "편입")));
        bindings.put("career.employmentType", nativeBinding(mrs2, "career.careerCriteriaCodeSn"));
        bindings.put("career.workingStatus", new LookupBinding("careers.career.employmentStatus",
            Map.of("재직중", "재직중", "퇴직", "퇴사")));
        bindings.put("career.entranceDate", new DirectBinding("careers.career.startDate"));
        bindings.put("career.leavingDate", new DirectBinding("careers.career.endDate"));
        bindings.put("career.company", new DirectBinding("careers.career.companyName"));
        bindings.put("career.department", new DirectBinding("careers.career.department"));
        bindings.put("career.position", new DirectBinding("careers.career.position"));
        bindings.put("career.assignedTask", new DirectBinding("careers.career.responsibilities"));
        bindings.put("career.retirementReason", new DirectBinding("careers.career.terminationReason"));
        return bindings;
    }

    /** One rule per allowed step-3 name. The language options are the measured page labels (exact match only). */
    private static List<FieldRule> extraRules() {
        LinkedHashMap<String, ValueBinding> bindings = new LinkedHashMap<String, ValueBinding>();
        bindings.put("certificate.licenseName", new DirectBinding("certifications.certificate.name"));
        bindings.put("certificate.organization", new DirectBinding("certifications.certificate.issuer"));
        bindings.put("certificate.acquireDate", new DirectBinding("certifications.certificate.acquisitionDate"));
        bindings.put("certificate.registNumber", new DirectBinding("certifications.certificate.registrationNo"));
        bindings.put("languageSkill.language", new LookupBinding("languages.languageSkill.language",
            HplaceCompanyFormPolicyFactory.identity("영어", "일본어", "중국어", "프랑스어", "독일어", "스페인어",
                "포르투갈어", "이탈리아어", "네덜란드어", "아랍어", "말레이시아어", "인도네시아어", "베트남어", "인도어",
                "태국어", "러시아어", "이란어", "터키어", "핀란드어", "노르웨이어", "헝가리어", "덴마크어", "미얀마어",
                "불가리아어", "폴란드어", "방글라데시어", "타직어", "스와힐리어", "키르키즈어")));
        ArrayList<FieldRule> rules = new ArrayList<FieldRule>();
        HplaceFormFingerprint.V1_EXTRA_FIELDS.forEach((name, control) -> {
            String key = name.substring("hplace.v1.".length());
            String[] parts = key.split("\\.");
            ValueBinding binding = bindings.get(parts[0] + "." + parts[2]);
            if (binding == null) throw new IllegalStateException("Missing Hplace v1 extra binding");
            rules.add(rule(key, control, binding));
        });
        return rules;
    }

    private static ActionStructure button(List<String> names) {
        return new ActionStructure(names, PreparationAnalysisRequest.FormElement.BUTTON, PreparationAnalysisRequest.FormControl.BUTTON);
    }

    private static ValueBinding mrs2Binding(List<FieldRule> mrs2, String key) {
        String name = "hplace.detail." + key;
        return mrs2.stream().filter(rule -> name.equals(rule.structuralName())).findFirst().orElseThrow().valueBinding();
    }

    private static ValueBinding nativeBinding(List<FieldRule> mrs2, String key) {
        String name = "hplace.mrs2." + key;
        return mrs2.stream().filter(rule -> name.equals(rule.structuralName())).findFirst().orElseThrow().valueBinding();
    }

    private static FieldRule rule(String key, FormControl control, ValueBinding binding) {
        String name = "hplace.v1." + key;
        return new FieldRule(name, control == FormControl.SELECT ? FormElement.SELECT : FormElement.INPUT,
            control, binding, false, name);
    }
}
