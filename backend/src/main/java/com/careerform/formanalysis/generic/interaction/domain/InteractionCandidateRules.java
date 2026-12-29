package com.careerform.formanalysis.generic.interaction.domain;

import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.CalendarStructure;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.RelationToTarget;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.ResultStructure;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;

/** 상호작용 후보가 역할에 맞는 요소인지 판정한다. 요청 검증과 답 검증이 함께 쓴다. */
public final class InteractionCandidateRules {

    private InteractionCandidateRules() {
    }

    public static boolean eligible(Role role, Candidate candidate) {
        if (!candidate.usable() || !candidate.writable()) {
            return false;
        }
        return switch (role) {
            case SEARCH_POPUP_OPENER -> searchOpener(candidate);
            case SEARCH_QUERY_INPUT -> queryInput(candidate);
            case SEARCH_SUBMIT -> searchSubmit(candidate);
            case SEARCH_RESULT_CONTAINER -> searchResult(candidate) && candidate.control() == Control.CONTAINER;
            case SEARCH_RESULT_ITEM -> searchResult(candidate) && candidate.control() == Control.ITEM;
            case SEARCH_RESULT_ACTION -> resultAction(candidate);
            case CALENDAR_OPENER -> calendarOpener(candidate);
            case CALENDAR_YEAR_TRIGGER, CALENDAR_YEAR_CONTROL, CALENDAR_MONTH_CONTROL,
                CALENDAR_DAY_CONTROL, CALENDAR_NAVIGATION, CALENDAR_APPLY -> calendarControl(role, candidate);
            case REPEAT_ADD, SECTION_REVEAL -> validStructureAction(candidate);
            case ROW_KIND_OPTION -> candidate.selectOption();
        };
    }

    private static boolean searchOpener(Candidate candidate) {
        return candidate.hasElement(Element.BUTTON, Element.LINK, Element.INPUT)
            && candidate.control() == Control.BUTTON
            && candidate.besideTarget();
    }

    private static boolean queryInput(Candidate candidate) {
        return candidate.element() == Element.INPUT
            && candidate.hasControl(Control.TEXT, Control.SEARCH)
            && candidate.inDialog();
    }

    private static boolean searchSubmit(Candidate candidate) {
        return candidate.hasElement(Element.BUTTON, Element.INPUT, Element.LINK)
            && candidate.hasControl(Control.BUTTON, Control.SUBMIT)
            && candidate.inDialog();
    }

    private static boolean searchResult(Candidate candidate) {
        return validStructure(candidate.structure())
            && candidate.semanticContext() == null
            && candidate.inDialog();
    }

    private static boolean resultAction(Candidate candidate) {
        return searchResult(candidate)
            && candidate.control() == Control.BUTTON
            && !candidate.structure().activation().equals("none");
    }

    private static boolean calendarOpener(Candidate candidate) {
        if (!validCalendarCandidate(Role.CALENDAR_OPENER, candidate)) {
            return false;
        }
        if (candidate.calendarStructure().ownership().equals("bound-target")) {
            return candidate.relationToTarget() == RelationToTarget.TARGET_CONTROL;
        }
        return candidate.relationToTarget() == RelationToTarget.SAME_FIELD_GROUP;
    }

    private static boolean calendarControl(Role role, Candidate candidate) {
        return validCalendarCandidate(role, candidate) && candidate.inDialog();
    }

    public static boolean validStructureAction(Candidate candidate) {
        return candidate.usable()
            && candidate.writable()
            && candidate.element() != Element.SELECT
            && candidate.control() == Control.BUTTON;
    }

    public static boolean validStructure(ResultStructure structure) {
        return structure != null
            && matches(structure.tag(), "div|li|span|ul|ol|table|tbody|tr|td|button|a|input")
            && matches(structure.ariaRole(), "none|list|listbox|row|listitem|option|button")
            && matches(structure.activation(), "none|native|inline-click|keyboard")
            && within(structure.depth(), 6)
            && within(structure.childCount(), 24);
    }

    private static boolean validCalendarStructure(CalendarStructure structure) {
        return structure != null
            && matches(structure.tag(), "input|img|button|select|table|a|div")
            && matches(structure.activation(), "click|focus|change|none")
            && matches(structure.ownership(), "linked-popup|single-field|adjacent-trigger|bound-target")
            && matches(structure.unit(), "month|day")
            && matches(structure.unitEvidence(), "target-format|target-label|month-options")
            && matches(structure.valueShape(), "none|year-options|month-options|day-grid|previous|next|apply")
            && consistentUnit(structure);
    }

    /** 월 목록을 근거로 삼았으면 단위도 월이어야 한다. */
    private static boolean consistentUnit(CalendarStructure structure) {
        return !structure.unitEvidence().equals("month-options") || structure.unit().equals("month");
    }

    private static boolean matches(String value, String allowed) {
        return value != null && value.matches(allowed);
    }

    private static boolean within(int value, int max) {
        return value >= 0 && value <= max;
    }

    public static boolean validCalendarCandidate(Role role, Candidate candidate) {
        CalendarStructure structure = candidate.calendarStructure();
        if (!validCalendarStructure(structure)) return false;
        return switch (role) {
            case CALENDAR_OPENER -> opensCalendar(structure);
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

    /** 클릭으로 열거나, 대상 입력칸에 포커스를 주면 열린다. */
    private static boolean opensCalendar(CalendarStructure structure) {
        if (!structure.valueShape().equals("none")) {
            return false;
        }
        if (structure.activation().equals("click")) {
            return true;
        }
        return structure.tag().equals("input")
            && structure.activation().equals("focus")
            && structure.ownership().equals("bound-target");
    }
}
