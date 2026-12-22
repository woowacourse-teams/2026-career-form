package com.careerform.formanalysis.ai.analyzer.choice;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.PromptSource;
import com.careerform.ai.policy.TokenLimitSplitter;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;

/**
 * 섹션마다 선택 모델 포트의 answer() 질문 하나를 만든다(공급자 중립).
 * 토큰 한도를 넘으면 {@link TokenLimitSplitter}로 질문 묶음을 반으로 나눠 다시 묻는다. 나눈 호출에도 전체 섹션
 * state를 보내 부모 참조가 유지된다. 질문 하나로도 넘는 섹션만 답 없이 두고 나머지 답은 남긴다.
 */
@RequiredArgsConstructor
public final class ChoiceSectionAnalyzer implements SectionAnalyzer, PromptSource {

    private static final String BOUNDARIES = "Boundaries: the applicant's own name, birth date and contact details are "
        + "PERSONAL, while contact details of other people such as references, guardians or family are NONE. "
        + "Employment at an organization is CAREER, while individual project work is PROJECT even when it was "
        + "done during employment. Language tests and language skills are LANGUAGE, while overseas stays, study "
        + "abroad or international activities are NONE. Certificates and licenses are CERTIFICATE, while awards "
        + "and contest prizes are NONE. Military service, veteran and disability sections are SENSITIVE; health "
        + "sections are NONE. Choose MIXED only when the section clearly combines several profile categories, "
        + "and ABSTAIN when the evidence is insufficient.";

    private static final Logger log = LoggerFactory.getLogger(ChoiceSectionAnalyzer.class);
    private static final TokenLimitSplitter SPLITTER = new TokenLimitSplitter("GENERIC_SECTIONS");

    private final ChoiceModel model;
    private final SectionCategories categories;
    private final TimeBudget timeBudget;

    @Override
    public Map<String, Classification> classify(List<SectionShape> sections) {
        if (sections.isEmpty()) {
            return Map.of();
        }
        Map<String, String> questionIds = new LinkedHashMap<>();
        for (SectionShape section : sections) {
            questionIds.put(section.sectionId(), "section_" + questionIds.size());
        }
        Map<String, String> criteria = criteria();
        Map<String, Object> state = new LinkedHashMap<>();
        Map<String, Question> questions = new LinkedHashMap<>();
        for (SectionShape section : sections) {
            String questionId = questionIds.get(section.sectionId());
            state.put(questionId, sectionState(section, questionIds));
            questions.put(questionId, Question.of(instructions(questionId), criteria));
        }
        Map<String, Object> sectionsState = Map.of("sections", state);
        // 시한 하나가 나눈 호출 전체를 덮는다. 답 맵은 안에서 만들어, 시한을 넘긴 일이 호출한 쪽의 맵을 건드리지 않는다.
        Map<String, Judgement> answers = timeBudget.call(() -> {
            Map<String, Judgement> collected = new HashMap<>();
            SPLITTER.ask(List.copyOf(questions.keySet()),
                batch -> call(sectionsState, batch, questions),
                ChoiceSectionAnalyzer::unanswered,
                collected);
            return collected;
        });
        Map<String, Classification> results = new LinkedHashMap<>();
        for (SectionShape section : sections) {
            Judgement judgement = answers.get(questionIds.get(section.sectionId()));
            if (judgement != null) {
                results.put(section.sectionId(), new Classification(judgement.choice(), judgement.confidence()));
            }
        }
        return results;
    }

    @Override
    public String promptSourceId() {
        return "section-classification";
    }

    @Override
    public Map<String, String> promptParts() {
        return promptParts(categories);
    }

    /** 평가와 호출 추적이 실제 질문에 쓰는 고정 문구를 함께 읽는다. */
    public static Map<String, String> promptParts(SectionCategories categories) {
        Map<String, String> parts = new TreeMap<>();
        parts.put("instructions", instructions(QUESTION_ID_PLACEHOLDER));
        categories.names().forEach(category -> parts.put("criterion." + category, criterion(category, categories)));
        return parts;
    }

    /** 묶음의 질문만 보내고 state는 전체 섹션을 그대로 보낸다. 질문 id가 바뀌지 않아 부모 참조가 유지된다. */
    private Map<String, Judgement> call(
        Map<String, Object> state,
        List<String> batch,
        Map<String, Question> questions
    ) {
        Map<String, Question> asked = new LinkedHashMap<>();
        batch.forEach(questionId -> asked.put(questionId, questions.get(questionId)));
        return model.answer(state, asked).judgements();
    }

    /** 질문 하나로도 토큰 한도를 넘은 섹션은 답 없이 둔다. 서비스가 그 섹션만 ABSTAIN으로 채운다. */
    private static Map<String, Judgement> unanswered(String questionId) {
        log.warn("GENERIC_SECTIONS_TOKEN_LIMIT_ABSTAINED questions=1");
        return Map.of();
    }

    private static String instructions(String questionId) {
        return "Classify section " + questionId + " of a job application form into exactly one applicant "
            + "profile category using only its sanitized title, field labels, control kinds, repeated flag and "
            + "parent section. " + BOUNDARIES;
    }

    private static Map<String, Object> sectionState(SectionShape section, Map<String, String> questionIds) {
        Map<String, Object> state = new LinkedHashMap<>();
        if (section.parentSectionId() != null) {
            state.put("parent", questionIds.get(section.parentSectionId()));
        }
        if (section.title() != null) {
            state.put("title", section.title());
        }
        state.put("labels", section.labels());
        state.put("controlKinds", section.controlKinds().stream()
            .map(kind -> kind.name().toLowerCase(Locale.ROOT)).toList());
        state.put("repeated", section.repeated());
        return state;
    }

    private Map<String, String> criteria() {
        Map<String, String> criteria = new LinkedHashMap<>();
        for (String category : categories.names()) {
            criteria.put(category, criterion(category, categories));
        }
        return criteria;
    }

    private static String criterion(String category, SectionCategories categories) {
        return switch (category) {
            case SectionCategories.MIXED ->
                "The section clearly combines items from two or more applicant profile categories.";
            case SectionCategories.ABSTAIN ->
                "The observed structure is insufficient to decide one category safely.";
            case SectionCategories.NONE ->
                "Not an applicant profile category: references, guardians, self-introduction or essays, consent, "
                    + "application route, file uploads, overseas experience, awards, health information or "
                    + "anything else. Health items: " + leaves(category, categories);
            default -> "The applicant's own " + category + " profile section with items such as: "
                + leaves(category, categories);
        };
    }

    private static String leaves(String category, SectionCategories categories) {
        return categories.keysOf(category).stream()
            .map(key -> key.substring(key.indexOf('.') + 1))
            .collect(Collectors.joining(", "));
    }
}
