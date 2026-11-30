package com.careerform.formanalysis.application;

import com.careerform.formanalysis.dto.InteractionDecisionRequest.CalendarStructure;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.RelationToTarget;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.ResultStructure;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Visibility;

/** 상호작용 후보가 역할에 맞는 요소인지 판정한다. 요청 검증과 답 검증이 함께 쓴다. */
final class InteractionCandidatePolicy {

    private InteractionCandidatePolicy() {
    }

    static boolean eligible(Role role, Candidate candidate) {
        if (candidate.visibility() != Visibility.VISIBLE
            || Boolean.TRUE.equals(candidate.disabled())
            || Boolean.TRUE.equals(candidate.inert())) {
            return false;
        }
        return switch (role) {
            case SEARCH_RESULT_CONTAINER, SEARCH_RESULT_ITEM, SEARCH_RESULT_ACTION ->
                !Boolean.TRUE.equals(candidate.readonly())
                    && validStructure(candidate.structure())
                    && candidate.semanticContext() == null
                    && (candidate.relationToTarget() == RelationToTarget.DIALOG_CONTROL
                        || candidate.relationToTarget() == RelationToTarget.SAME_CONTAINER)
                    && (role == Role.SEARCH_RESULT_CONTAINER ? candidate.control() == Control.CONTAINER
                        : role == Role.SEARCH_RESULT_ITEM ? candidate.control() == Control.ITEM
                        : candidate.control() == Control.BUTTON && !candidate.structure().activation().equals("none"));
            case SEARCH_POPUP_OPENER -> !Boolean.TRUE.equals(candidate.readonly())
                && (candidate.element() == Element.BUTTON
                    || candidate.element() == Element.LINK
                    || candidate.element() == Element.INPUT)
                && candidate.control() == Control.BUTTON
                && (candidate.relationToTarget()
                    == RelationToTarget.SAME_FIELD_GROUP
                    || candidate.relationToTarget()
                        == RelationToTarget.SAME_REPEAT_ROW);
            case SEARCH_QUERY_INPUT -> !Boolean.TRUE.equals(candidate.readonly())
                && candidate.element() == Element.INPUT
                && (candidate.control() == Control.TEXT
                    || candidate.control() == Control.SEARCH)
                && (candidate.relationToTarget()
                    == RelationToTarget.DIALOG_CONTROL
                    || candidate.relationToTarget()
                        == RelationToTarget.SAME_CONTAINER);
            case SEARCH_SUBMIT -> !Boolean.TRUE.equals(candidate.readonly())
                && (candidate.element() == Element.BUTTON
                    || candidate.element() == Element.INPUT
                    || candidate.element() == Element.LINK)
                && (candidate.control() == Control.BUTTON
                    || candidate.control() == Control.SUBMIT)
                && (candidate.relationToTarget()
                    == RelationToTarget.DIALOG_CONTROL
                    || candidate.relationToTarget()
                        == RelationToTarget.SAME_CONTAINER);
            case CALENDAR_OPENER, CALENDAR_YEAR_TRIGGER, CALENDAR_YEAR_CONTROL,
                CALENDAR_MONTH_CONTROL, CALENDAR_DAY_CONTROL, CALENDAR_NAVIGATION, CALENDAR_APPLY ->
                    eligibleCalendar(role, candidate);
            case REPEAT_ADD, SECTION_REVEAL -> validStructureAction(candidate);
            case ROW_KIND_OPTION -> !Boolean.TRUE.equals(candidate.readonly()) && isSelectOption(candidate);
        };
    }

    private static boolean eligibleCalendar(Role role, Candidate candidate) {
        if (Boolean.TRUE.equals(candidate.readonly()) || !validCalendarCandidate(role, candidate)) return false;
        if (role == Role.CALENDAR_OPENER) {
            return "bound-target".equals(candidate.calendarStructure().ownership())
                ? candidate.relationToTarget() == RelationToTarget.TARGET_CONTROL
                : candidate.relationToTarget() == RelationToTarget.SAME_FIELD_GROUP;
        }
        return candidate.relationToTarget() == RelationToTarget.DIALOG_CONTROL
            || candidate.relationToTarget() == RelationToTarget.SAME_CONTAINER;
    }

    static boolean isStructureActionRole(Role role) {
        return role == Role.REPEAT_ADD || role == Role.SECTION_REVEAL;
    }

    static boolean validStructureAction(Candidate candidate) {
        return candidate.visibility() == Visibility.VISIBLE
            && !Boolean.TRUE.equals(candidate.disabled())
            && !Boolean.TRUE.equals(candidate.readonly())
            && !Boolean.TRUE.equals(candidate.inert())
            && candidate.element() != Element.SELECT
            && candidate.control() == Control.BUTTON;
    }

    static boolean isSelectOption(Candidate candidate) {
        return candidate.element() == Element.SELECT && candidate.control() == Control.OPTION;
    }

    static boolean isCalendarRole(Role role) {
        return role.name().startsWith("CALENDAR_");
    }

    static boolean validStructure(ResultStructure structure) {
        return structure != null && structure.tag() != null
            && structure.tag().matches("div|li|span|ul|ol|table|tbody|tr|td|button|a|input")
            && structure.ariaRole() != null && structure.ariaRole().matches("none|list|listbox|row|listitem|option|button")
            && structure.activation() != null && structure.activation().matches("none|native|inline-click|keyboard")
            && structure.depth() >= 0 && structure.depth() <= 6
            && structure.childCount() >= 0 && structure.childCount() <= 24;
    }

    private static boolean validCalendarStructure(CalendarStructure structure) {
        return structure != null
            && structure.tag() != null && structure.tag().matches("input|img|button|select|table|a|div")
            && structure.activation() != null && structure.activation().matches("click|focus|change|none")
            && structure.ownership() != null
            && structure.ownership().matches("linked-popup|single-field|adjacent-trigger|bound-target")
            && structure.unit() != null && structure.unit().matches("month|day")
            && structure.unitEvidence() != null
            && structure.unitEvidence().matches("target-format|target-label|month-options")
            && (!structure.unitEvidence().equals("month-options") || structure.unit().equals("month"))
            && structure.valueShape() != null
            && structure.valueShape().matches("none|year-options|month-options|day-grid|previous|next|apply");
    }

    static boolean validCalendarCandidate(Role role, Candidate candidate) {
        CalendarStructure structure = candidate.calendarStructure();
        if (!validCalendarStructure(structure)) return false;
        return switch (role) {
            case CALENDAR_OPENER -> structure.valueShape().equals("none")
                && (structure.activation().equals("click") || structure.tag().equals("input")
                    && structure.activation().equals("focus") && structure.ownership().equals("bound-target"));
            case CALENDAR_YEAR_TRIGGER -> structure.activation().equals("click")
                && structure.valueShape().equals("none");
            case CALENDAR_YEAR_CONTROL -> structure.tag().equals("select")
                && structure.activation().equals("change") && structure.valueShape().equals("year-options");
            case CALENDAR_MONTH_CONTROL -> structure.tag().equals("select")
                && structure.activation().equals("change") && structure.valueShape().equals("month-options");
            case CALENDAR_DAY_CONTROL -> structure.unit().equals("day") && structure.activation().equals("click")
                && structure.valueShape().equals("day-grid");
            case CALENDAR_NAVIGATION -> structure.activation().equals("click")
                && (structure.valueShape().equals("previous") || structure.valueShape().equals("next"));
            case CALENDAR_APPLY -> structure.activation().equals("click") && structure.valueShape().equals("apply");
            default -> false;
        };
    }
}
