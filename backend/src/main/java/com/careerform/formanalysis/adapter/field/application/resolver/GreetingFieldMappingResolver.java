package com.careerform.formanalysis.adapter.field.application.resolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.RepeatContext;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;

/** Exact Greeting names, with independently verified profile row metadata. */
public final class GreetingFieldMappingResolver implements FieldMappingResolver {

    private static final Map<String, String> REPEATED_GROUPS = Map.of(
        "educationalBackground.universities", "educationuniversity",
        "educationalBackground.graduateSchools", "educationgraduateschool",
        "workHistory.workExperiences", "careerscareer",
        "languagesCertificationsAndOtherActivity.certifiedLanguageTests", "languageslanguagetest",
        "languagesCertificationsAndOtherActivity.foreignLanguageProficiencies", "languageslanguageskill",
        "languagesCertificationsAndOtherActivity.certificatesLicenses", "certificationscertificate",
        "workHistory.projects", "projectsproject");
    private static final Pattern REPEATED_NAME = Pattern.compile(
        "^(" + REPEATED_GROUPS.keySet().stream().map(Pattern::quote).collect(Collectors.joining("|"))
            + ")\\.(0|[1-9][0-9]{0,2})\\.(.+)$");
    private final List<FieldRule> rules;

    public GreetingFieldMappingResolver(CompanyFormPolicy policy) {
        rules = policy.fieldRules();
    }

    private static final String ENGLISH_NAME = "basicInformation.englishName";
    private static final String HIGH_SCHOOL_PREFIX = "educationalBackground.highSchool.";

    private record Answer(FieldCandidate candidate, Result result) {
    }

    @Override
    public Resolution resolve(FieldsAnalysisRequest request) {
        List<Answer> answers = new ArrayList<>();
        for (Section section : request.sections()) {
            section.fields().forEach(candidate -> answers.add(answer(candidate, null, false)));
            if (section.items() == null) {
                continue;
            }
            for (Item item : section.items()) {
                item.fields().forEach(candidate -> answers.add(answer(candidate, item.itemGroupId(), true)));
            }
        }
        return new Resolution(request.schemaVersion(), request.snapshotId(), withoutAmbiguousNames(answers));
    }

    private Answer answer(FieldCandidate candidate, String itemGroupId, boolean repeated) {
        return new Answer(candidate, match(candidate, itemGroupId, repeated));
    }

    /** 같은 이름이 여러 칸에 맞으면 모두 버린다. 영문 이름은 이름이 같은 칸이 둘 이상이면 버린다. */
    private static List<Result> withoutAmbiguousNames(List<Answer> answers) {
        Map<String, Integer> nameCounts = new HashMap<>();
        Map<String, Integer> matchedCounts = new HashMap<>();
        for (Answer answer : answers) {
            String name = answer.candidate().domName();
            if (name != null) {
                nameCounts.merge(name, 1, Integer::sum);
            }
            if (answer.result().matched()) {
                matchedCounts.merge(name, 1, Integer::sum);
            }
        }
        return answers.stream()
            .map(answer -> {
                String name = answer.candidate().domName();
                Map<String, Integer> counts = ENGLISH_NAME.equals(name) ? nameCounts : matchedCounts;
                if (answer.result().matched() && counts.get(name) > 1) {
                    return new NoMatch(answer.candidate().candidateId());
                }
                return answer.result();
            })
            .toList();
    }

    private Result match(FieldCandidate candidate, String itemGroupId, boolean repeated) {
        String name = ruleName(candidate, itemGroupId, repeated);
        if (name == null) {
            return new NoMatch(candidate.candidateId());
        }
        List<FieldRule> matches = rules.stream()
            .filter(rule -> matches(rule, name, itemGroupId, candidate))
            .toList();
        if (matches.size() != 1) {
            return new NoMatch(candidate.candidateId());
        }
        FieldRule rule = matches.getFirst();
        return Match.of(candidate.candidateId(), rule.valueBinding(), rule.allowReadonlyWrite());
    }

    /** 규칙을 찾을 이름. 반복 행 번호는 *로 바꾸고, 행 정보가 맞지 않으면 null이다. */
    private String ruleName(FieldCandidate candidate, String itemGroupId, boolean repeated) {
        String name = candidate.domName();
        if (name == null) {
            return null;
        }
        Matcher row = REPEATED_NAME.matcher(name);
        if (row.matches()) {
            String group = REPEATED_GROUPS.get(row.group(1));
            int rowIndex = Integer.parseInt(row.group(2));
            return validRow(candidate, itemGroupId, group, rowIndex, false) ? row.group(1) + ".*." + row.group(3) : null;
        }
        if (name.startsWith(HIGH_SCHOOL_PREFIX)) {
            return validRow(candidate, itemGroupId, "educationhighschool", 0, true) ? name : null;
        }
        return repeated ? null : name;
    }

    private static boolean matches(FieldRule rule, String name, String itemGroupId, FieldCandidate candidate) {
        return name.equals(rule.structuralName())
            && name.equals(rule.requiredDomName())
            && Objects.equals(itemGroupId, rule.requiredItemGroupId())
            && candidate.element() == rule.element()
            && candidate.control() == rule.control();
    }

    private boolean validRow(FieldCandidate candidate, String itemGroupId, String group, int index, boolean singleton) {
        RepeatContext repeat = candidate.repeat();
        return group.equals(itemGroupId) && repeat != null && group.equals(repeat.groupId())
            && repeat.rowIndex() != null && repeat.rowIndex() == index && index <= 127
            && repeat.rowCount() != null && repeat.rowCount() > index && repeat.rowCount() <= 128
            && (!singleton || repeat.rowCount() == 1);
    }
}
