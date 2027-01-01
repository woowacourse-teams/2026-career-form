package com.careerform.formanalysis.policy.infrastructure.mongo.factory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
import com.careerform.formanalysis.policy.domain.LotteFormFingerprint;

/**
 * 롯데그룹 통합 채용 지원서({@code recruit.lotte.co.kr/apply/write/*})의 코드 안 정책. 저장하지 않는다.
 * 선택지 라벨은 화면에서 확인한 목록이며 정확히 같은 라벨만 고른다.
 */
public final class LotteCompanyFormPolicyFactory {
    private static final String COMPANY_KEY = "lotte";
    private static final long VERSION = 1;
    private static final String UNIVERSITY_ADD = "lotte.university.add";
    private static final String LANGUAGE_ADD = "lotte.language.add";
    private static final String CERTIFICATE_ADD = "lotte.certificate.add";
    private static final String CAREER_ADD = "lotte.career.add";
    private static final String PROJECT_ADD = "lotte.project.add";
    /** 행 추가가 없는 학력 칸(최종학력·고등학교·전문대학·대학원 석사·박사)은 한 행이다. */
    private static final int SINGLE_ROW = 1;
    /** 화면 안내의 최대 행 수: 대학교 3개, 어학 3개, 자격 3개, 경력 10개, 프로젝트 10개. */
    private static final int UNIVERSITY_ROWS = 3;
    private static final int LANGUAGE_ROWS = 3;
    private static final int CERTIFICATE_ROWS = 3;
    private static final int CAREER_ROWS = 10;
    private static final int PROJECT_ROWS = 10;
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

    private static final List<String> DESIRED_POSITIONS = List.of("사장", "부사장", "전무", "상무", "S", "M", "SA", "A",
        "JA", "GL5", "GL4", "GL3", "GL2", "GL1");

    private LotteCompanyFormPolicyFactory() {
    }

    public static CompanyFormPolicy create(Predicate<String> isSupportedProfileKey) {
        List<FieldRule> rules = new ArrayList<FieldRule>(personalRules());
        rules.addAll(rowRules("finalEducation", SINGLE_ROW, finalEducationBindings()));
        rules.addAll(rowRules("highSchool", SINGLE_ROW, highSchoolBindings()));
        rules.addAll(rowRules("college", SINGLE_ROW, universityBindings()));
        rules.addAll(rowRules("university", UNIVERSITY_ROWS, universityBindings()));
        rules.addAll(rowRules("university", UNIVERSITY_ROWS, additionalMajorBindings()));
        rules.addAll(rowRules("master", SINGLE_ROW, graduateBindings()));
        rules.addAll(rowRules("doctor", SINGLE_ROW, graduateBindings()));
        rules.addAll(rowRules("language", LANGUAGE_ROWS, languageBindings()));
        rules.addAll(rowRules("certificate", CERTIFICATE_ROWS, certificateBindings()));
        rules.addAll(rowRules("compensation", SINGLE_ROW, compensationBindings()));
        rules.addAll(rowRules("career", CAREER_ROWS, careerBindings()));
        rules.addAll(rowRules("project", PROJECT_ROWS, projectBindings()));
        List<String> adds = List.of(UNIVERSITY_ADD, LANGUAGE_ADD, CERTIFICATE_ADD, CAREER_ADD, PROJECT_ADD);
        PreparationFingerprint preparation = new PreparationFingerprint(Set.of(LotteFormFingerprint.HISTORY_SECTION),
            List.of(new ActionStructure(adds, PreparationAnalysisRequest.FormElement.BUTTON,
                PreparationAnalysisRequest.FormControl.BUTTON)));
        // 공통 정책 계약이 빈 필수 칸을 받지 않아 적는 값이다. 롯데 요청은 LotteFormFingerprint가 판별하고
        // 영문이름을 요구하지 않는다.
        FieldsFingerprint fields = new FieldsFingerprint(Set.of(LotteFormFingerprint.PERSONAL_SECTION),
            List.of(new FieldStructure(personal("englishName"), FormElement.INPUT, FormControl.TEXT)), false);
        List<ActionRule> actions = adds.stream().map(name -> new ActionRule(name, ActionKind.ADD, null)).toList();
        return CompanyFormPolicy.create(COMPANY_KEY, VERSION, preparation, fields, actions, rules,
            isSupportedProfileKey);
    }

    private static List<FieldRule> personalRules() {
        ArrayList<FieldRule> rules = new ArrayList<FieldRule>();
        rules.add(rule(personal("englishName"), FormControl.TEXT,
            new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST)));
        rules.add(rule(personal("nationality"), FormControl.SELECT,
            new LookupBinding("personal.personal.nationality", identity(ASIA_NATIONS))));
        rules.add(rule(personal("address"), FormControl.TEXT, new DirectBinding("contact.contact.addressLine1")));
        rules.add(rule(personal("addressDetail"), FormControl.TEXT,
            new DirectBinding("contact.contact.addressLine2")));
        // 가점 비율(5%·10%)은 프로필에 없어 비대상만 고른다.
        rules.add(rule(personal("veteranRate"), FormControl.RADIO,
            new LookupBinding("veteran.veteran.veteranStatus", Map.of("비대상", "비대상"))));
        rules.add(rule(personal("disability"), FormControl.RADIO,
            new DerivedBinding(DerivedRecipe.BOOLEAN_YN, "disability.disability.disabilityStatus", "대상", "비대상")));
        // 화면의 병역여부는 복무 형태별 선택지다. 확장은 병역구분이 비면 이 표에서 병역(미필·면제)을 찾는다.
        // 상근예비역은 단기사병과 같은 제도인지 정할 수 없어 고르지 않는다.
        rules.add(rule(personal("militaryType"), FormControl.SELECT, new LookupBinding("military.military.militaryType",
            Map.of("현역병", "사병(전역(예정))", "공익근무요원", "공익근무요원(전역(예정))",
                "전문연구요원", "병역특례(전역(예정))", "산업기능요원", "병역특례(전역(예정))",
                "미필", "미필(미입대)", "면제", "면제"))));
        rules.add(rule(personal("militaryBranch"), FormControl.SELECT, new LookupBinding(
            "military.military.militaryBranch", Map.of("육군", "육군", "해군", "해군", "공군", "공군",
                "해병대", "해병", "의무경찰", "의경", "의무소방", "의무소방"))));
        rules.add(rule(personal("militarySpecialty"), FormControl.SELECT,
            new LookupBinding("military.military.militarySpecialty", specialties())));
        rules.add(rule(personal("militaryRank"), FormControl.SELECT,
            new LookupBinding("military.military.militaryRank", identity(List.of("이병", "일병", "상병", "병장")))));
        rules.add(rule(personal("serviceStartDate"), FormControl.TEXT,
            new DirectBinding("military.military.serviceStartDate")));
        rules.add(rule(personal("serviceEndDate"), FormControl.TEXT,
            new DirectBinding("military.military.serviceEndDate")));
        return rules;
    }

    private record RowBinding(FormControl control, ValueBinding binding) {
    }

    /**
     * 최종학력. 석박사통합은 석사와 박사 중 어느 쪽인지 프로필로 정할 수 없어 고르지 않는다.
     */
    private static Map<String, RowBinding> finalEducationBindings() {
        return Map.of("level", select("education.university.latestEducationType",
            Map.of("고등학교", "고등학교", "전문대학(전문학사)", "전문학사", "대학(학사)", "학사",
                "대학원(석사)", "석사", "대학원(박사)", "박사")));
    }

    /** 고등학교. 소재지는 화면의 시도 전체 이름으로 고른다. 해외는 국내 소재지 선택지가 아니다. */
    private static Map<String, RowBinding> highSchoolBindings() {
        String profile = "education.highSchool.";
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("school", text(profile + "schoolName"));
        bindings.put("graduationMonth", text(profile + "endDate"));
        bindings.put("location", select(profile + "schoolRegion", schoolRegions()));
        return bindings;
    }

    /**
     * 대학교·전문대학 행. 학교명·주전공은 화면의 학교 검색 창에서 정확히 같은 이름을 고른다.
     * 재학·중퇴·휴학은 화면의 졸업여부에 같은 뜻의 선택지가 없어 고르지 않는다. 두 칸은 같은
     * 프로필 섹션을 쓰고, 어느 항목이 어느 칸으로 가는지는 확장이 학교 유형으로 정한다.
     */
    private static Map<String, RowBinding> universityBindings() {
        String profile = "education.university.";
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("school", text(profile + "schoolName"));
        bindings.put("major", text(profile + "majorName"));
        bindings.put("entranceMonth", text(profile + "startDate"));
        bindings.put("graduationMonth", text(profile + "endDate"));
        bindings.put("gpa", text(profile + "gpaScore"));
        bindings.put("credits", text(profile + "totalCredits"));
        bindings.put("entranceType", select(profile + "transferStatus", Map.of("비해당", "입학", "해당", "편입")));
        bindings.put("graduationType", select(profile + "completionStatus",
            Map.of("졸업예정", "졸업예정", "졸업", "졸업", "수료", "수료")));
        bindings.put("gpaScale", select(profile + "gpaScale",
            Map.of("4.00", "4.0 만점", "4.30", "4.3 만점", "4.50", "4.5 만점", "100.00", "100 만점")));
        return bindings;
    }

    /** 대학교 행에만 있는 복수전공·부전공. 주전공과 같은 검색 창에서 정확히 같은 이름을 고른다. */
    private static Map<String, RowBinding> additionalMajorBindings() {
        return Map.of("secondMajor", text("education.university.additionalMajorName"),
            "minor", text("education.university.minorName"));
    }

    /**
     * 대학원 석사·박사 칸. 입학구분·졸업구분·만점기준은 프로필에서 자유 글자라 화면 선택지와
     * 글자가 같은 값만 고른다. 입학구분은 뜻이 같은 신입학·편입학도 잇는다. 프로필에 이수학점이 없어
     * 이수학점 칸은 쓰지 않는다. 논문 첫부는 범위 밖이다.
     */
    private static Map<String, RowBinding> graduateBindings() {
        String profile = "education.graduateSchool.";
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("school", text(profile + "schoolName"));
        bindings.put("major", text(profile + "majorName"));
        bindings.put("entranceMonth", text(profile + "startDate"));
        bindings.put("graduationMonth", text(profile + "endDate"));
        bindings.put("gpa", text(profile + "gpaScore"));
        bindings.put("entranceType", select(profile + "admissionType",
            Map.of("입학", "입학", "신입학", "입학", "편입", "편입", "편입학", "편입")));
        bindings.put("graduationType", select(profile + "completionStatus",
            Map.of("졸업예정", "졸업예정", "졸업", "졸업", "수료", "수료")));
        bindings.put("gpaScale", select(profile + "gpaScale", Map.of("4.0", "4.0 만점", "4.00", "4.0 만점",
            "4.3", "4.3 만점", "4.30", "4.3 만점", "4.5", "4.5 만점", "4.50", "4.5 만점", "100", "100 만점",
            "100.00", "100 만점")));
        bindings.put("thesisTitle", text(profile + "thesisTitle"));
        bindings.put("thesisSummary", textarea(profile + "thesisSummary"));
        return bindings;
    }

    /**
     * 어학 행. 화면의 어학 검색 창에서 언어·시험명·점수·취득일을 함께 고른다. 언어는 프로필 언어와
     * 글자가 같은 선택지로 고르고, 행에는 그 언어 이름이 남는다.
     */
    private static Map<String, RowBinding> languageBindings() {
        String profile = "languages.languageTest.";
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("language", text(profile + "language"));
        bindings.put("testName", text(profile + "testName"));
        bindings.put("score", text(profile + "grade"));
        bindings.put("acquisitionDate", text(profile + "acquisitionDate"));
        return bindings;
    }

    /** 자격 행. 자격명·발행기관은 화면의 자격 검색 창에서 함께 고른다. */
    private static Map<String, RowBinding> certificateBindings() {
        String profile = "certifications.certificate.";
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("name", text(profile + "name"));
        bindings.put("issuer", text(profile + "issuer"));
        bindings.put("acquisitionDate", text(profile + "acquisitionDate"));
        bindings.put("registrationNo", text(profile + "registrationNo"));
        return bindings;
    }

    /** 경력사항 위의 희망연봉과 희망직급. 희망직급은 화면 선택지와 글자가 같은 값만 고른다. */
    private static Map<String, RowBinding> compensationBindings() {
        return Map.of("salary", text("compensation.compensation.desiredSalary"),
            "position", select("compensation.compensation.desiredPosition", identity(DESIRED_POSITIONS)));
    }

    /** 경력 행. 최종직위는 화면의 직급·직책 중 어느 쪽인지 정할 수 없어 쓰지 않는다. */
    private static Map<String, RowBinding> careerBindings() {
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("companyName", text("careers.career.companyName"));
        bindings.put("employmentStatus", select("careers.career.employmentStatus", Map.of("재직중", "재직", "퇴직", "퇴직")));
        bindings.put("startMonth", text("careers.career.startDate"));
        bindings.put("endMonth", text("careers.career.endDate"));
        bindings.put("terminationReason", text("careers.career.terminationReason"));
        // 아르바이트·기타는 화면에 같은 뜻의 선택지가 없어 고르지 않는다.
        bindings.put("employmentType", select("careers.career.employmentType", Map.of("정규", "정규직", "계약", "계약직",
            "인턴", "인턴", "파견", "파견직", "프리랜서", "프리랜서", "병역특례", "병역특례", "개인사업", "개인사업자")));
        bindings.put("department", text("careers.career.department"));
        bindings.put("responsibilities", textarea("careers.career.responsibilities"));
        return bindings;
    }

    private static Map<String, RowBinding> projectBindings() {
        LinkedHashMap<String, RowBinding> bindings = new LinkedHashMap<String, RowBinding>();
        bindings.put("name", text("projects.project.projectName"));
        bindings.put("details", textarea("projects.project.activityDetails"));
        bindings.put("organization", text("projects.project.organization"));
        bindings.put("startMonth", text("projects.project.startDate"));
        bindings.put("endMonth", text("projects.project.endDate"));
        bindings.put("role", text("projects.project.role"));
        return bindings;
    }

    /** 행 i의 칸 이름은 {@code lotte.<group>.<i>.<field>}이고 바인딩은 행과 상관없이 같다. */
    private static List<FieldRule> rowRules(String group, int maxRows, Map<String, RowBinding> bindings) {
        ArrayList<FieldRule> rules = new ArrayList<FieldRule>();
        for (int row = 0; row < maxRows; row++) {
            for (Map.Entry<String, RowBinding> field : bindings.entrySet()) {
                rules.add(rule("lotte." + group + "." + row + "." + field.getKey(), field.getValue().control(),
                    field.getValue().binding()));
            }
        }
        return rules;
    }

    private static RowBinding text(String profileFieldKey) {
        return new RowBinding(FormControl.TEXT, new DirectBinding(profileFieldKey));
    }

    private static RowBinding select(String profileFieldKey, Map<String, String> optionMap) {
        return new RowBinding(FormControl.SELECT, new LookupBinding(profileFieldKey, optionMap));
    }

    private static RowBinding textarea(String profileFieldKey) {
        return new RowBinding(FormControl.TEXTAREA, new DirectBinding(profileFieldKey));
    }

    private static String personal(String key) {
        return "lotte.personal." + key;
    }

    /**
     * 병과 선택지. 프로필이 "통신병"처럼 병과 이름 뒤에 "병"을 붙여 적으면 같은 병과로 본다.
     * 이미 "병"으로 끝나는 병과(보병·포병·헌병·공병)는 그대로다.
     */
    private static Map<String, String> specialties() {
        LinkedHashMap<String, String> options = new LinkedHashMap<String, String>(identity(MILITARY_SPECIALTIES));
        MILITARY_SPECIALTIES.stream().filter(label -> !label.endsWith("병"))
            .forEach(label -> options.putIfAbsent(label + "병", label));
        return Map.copyOf(options);
    }

    /** 학교 소재지. 프로필의 짧은 시도 이름과 표준값 id를 화면의 전체 이름으로 바꾼다. */
    private static Map<String, String> schoolRegions() {
        HashMap<String, String> regions = new HashMap<String, String>();
        List.of(List.of("seoul", "서울", "서울특별시"), List.of("busan", "부산", "부산광역시"),
            List.of("daegu", "대구", "대구광역시"), List.of("incheon", "인천", "인천광역시"),
            List.of("gwangju", "광주", "광주광역시"), List.of("daejeon", "대전", "대전광역시"),
            List.of("ulsan", "울산", "울산광역시"), List.of("sejong", "세종", "세종특별자치시"),
            List.of("gyeonggi", "경기", "경기도"), List.of("gangwon", "강원", "강원도"),
            List.of("chungbuk", "충북", "충청북도"), List.of("chungnam", "충남", "충청남도"),
            List.of("jeonbuk", "전북", "전라북도"), List.of("jeonnam", "전남", "전라남도"),
            List.of("gyeongbuk", "경북", "경상북도"), List.of("gyeongnam", "경남", "경상남도"),
            List.of("jeju", "제주", "제주특별자치도")).forEach(region -> {
                regions.put("region:" + region.get(0), region.get(2));
                regions.put(region.get(1), region.get(2));
            });
        return Map.copyOf(regions);
    }

    private static Map<String, String> identity(List<String> labels) {
        return labels.stream().collect(Collectors.toUnmodifiableMap(label -> label, label -> label));
    }

    private static FieldRule rule(String name, FormControl control, ValueBinding binding) {
        FormElement element = control == FormControl.SELECT ? FormElement.SELECT
            : control == FormControl.TEXTAREA ? FormElement.TEXTAREA : FormElement.INPUT;
        return new FieldRule(name, element, control, binding, false, name);
    }
}
