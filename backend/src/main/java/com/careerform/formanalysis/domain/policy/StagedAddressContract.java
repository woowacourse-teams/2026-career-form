package com.careerform.formanalysis.domain.policy;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.domain.policy.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.domain.policy.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DirectBinding;
import com.careerform.formanalysis.api.dto.response.ExecutionPolicy;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;

/** Bounded local address commit, separate from ordinary writable native fields. */
public final class StagedAddressContract {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> SELECTORS = List.of("rowSelector", "triggerSelector", "postcodeSelector", "modalSelector",
        "contentSelector", "querySelector", "searchSelector", "resultsSelector", "resultSelector", "resultAddressSelector",
        "resultPostcodeSelector", "resultSelectSelector", "commitSelector", "confirmSelector", "confirmOkSelector",
        "confirmCancelSelector", "modalCloseSelector");
    private static final List<String> LABELS = List.of("sectionId", "actionId", "triggerLabel", "searchLabel", "commitLabel",
        "confirmMessage", "confirmOkLabel", "confirmCancelLabel");

    private StagedAddressContract() { }

    public static JsonNode address(ExecutionPolicy execution) {
        return MAPPER.valueToTree(execution).path("browserPolicy").path("nativeForm").path("address");
    }

    public static void validate(JsonNode a, List<FieldRule> rules, JsonNode action) {
        HashSet<String> allowed = new HashSet<>(SELECTORS);
        allowed.addAll(LABELS);
        allowed.addAll(List.of("protocol", "enabled", "fields", "stageSelectors", "stagePostcodePlaceholder", "activation", "timeoutMs"));
        require(keys(a, allowed) && a.path("protocol").asText().equals("STAGED_MODAL_COMMIT") && a.path("enabled").isBoolean()
            && a.path("timeoutMs").isIntegralNumber() && a.path("timeoutMs").asInt() >= 1000 && a.path("timeoutMs").asInt() <= 5000);
        for (String key : SELECTORS) require(text(a.path(key)));
        for (String key : LABELS) require(text(a.path(key)));
        require(a.path("sectionId").asText().equals("hplace-mrs2-currentAddress")
            && a.path("actionId").asText().equals("hplace.mrs2.currentAddress.search")
            && action.path("domId").equals(a.path("actionId")) && action.path("element").asText().equals("button")
            && !action.has("domName"));
        Map<String, String> fixedTargets = Map.ofEntries(
            Map.entry("rowSelector", "section.writeResume[data-code=\"13\"] div[data-row=\"address\"].address"),
            Map.entry("triggerSelector", "div.addresszipcode button[type=\"button\"][data-type=\"currentAddress\"]"),
            Map.entry("modalSelector", "#modal.modal-bg"),
            Map.entry("contentSelector", ".modal"),
            Map.entry("commitSelector", "button[data-button=\"modalSubmit\"]"),
            Map.entry("commitLabel", "저장"),
            Map.entry("confirmSelector", "#wrapDialog > #Dialog"),
            Map.entry("confirmOkSelector", "button[data-button=\"ok\"]"),
            Map.entry("confirmOkLabel", "확인"),
            Map.entry("confirmCancelSelector", "button[data-button=\"cancel\"]"),
            Map.entry("confirmCancelLabel", "취소"),
            Map.entry("modalCloseSelector", "button[data-button=\"modalClose\"]"),
            Map.entry("sectionId", "hplace-mrs2-currentAddress"),
            Map.entry("actionId", "hplace.mrs2.currentAddress.search"));
        fixedTargets.forEach((key, value) -> require(a.path(key).asText().equals(value)));
        require(a.path("stageSelectors").equals(MAPPER.valueToTree(List.of(".internal input.postcode", ".internal input.address",
            ".internal input.details"))));
        require(a.path("activation").isArray() && a.path("activation").size() == 1);
        JsonNode activation = a.path("activation").get(0);
        require(keys(activation, Set.of("op", "target")) && activation.path("op").asText().equals("ACTIVATE_PRIMARY")
            && activation.path("target").asText().equals("commit"));
        require(a.path("stageSelectors").isArray() && a.path("stageSelectors").size() == 3);
        require(text(a.path("stagePostcodePlaceholder")) && a.path("stagePostcodePlaceholder").asText().length() <= 10);
        HashSet<String> stages = new HashSet<String>();
        for (JsonNode s : a.path("stageSelectors")) require(text(s) && stages.add(s.asText()));
        JsonNode fields = a.path("fields");
        require(fields.isArray() && fields.size() == 3);
        List<String> suffixes = List.of("zipCode", "address", "detailAddress");
        List<String> profile =
            List.of("contact.contact.postalCode", "contact.contact.addressLine1", "contact.contact.addressLine2");
        for (int i = 0; i < 3; i++) {
            JsonNode f = fields.get(i);
            String name = "hplace.mrs2.currentAddress." + suffixes.get(i);
            require(keys(f, Set.of("name", "rawName", "key", "readonly", "hidden", "legacyName")) && f.path("name").asText().equals(name)
                && f.path("rawName").asText().equals("currentAddress." + suffixes.get(i)) && f.path("key").asText().equals(profile.get(i))
                && f.path("readonly").isBoolean() && f.path("readonly").asBoolean() == (i == 1)
                && f.path("hidden").isBoolean() && f.path("hidden").asBoolean() == (i == 0)
                && (i == 2 ? f.path("legacyName").asText().equals(HplaceFormFingerprint.DETAIL_ADDRESS) : !f.has("legacyName")));
            final String key = profile.get(i);
            require(rules.stream().filter(r -> r.structuralName().equals(name) && name.equals(r.requiredDomName())
                && r.requiredItemGroupId() == null
                && r.element() == FieldsAnalysisRequest.FormElement.INPUT && r.control() == FieldsAnalysisRequest.FormControl.TEXT
                && r.valueBinding().equals(new DirectBinding(key)) && !r.allowReadonlyWrite()).count() == 1);
        }
    }

    public static List<ActionStructure> actions(CompanyFormPolicy policy) {
        JsonNode a = policy.stagedAddress();
        return a.path("enabled").asBoolean()
            ? List.of(ActionStructure.of(a.path("actionId").asText(), PreparationAnalysisRequest.FormElement.BUTTON,
                PreparationAnalysisRequest.FormControl.BUTTON))
            : List.of();
    }

    public static boolean preparation(JsonNode a, PreparationAnalysisRequest.Section s, Set<String> ids) {
        if (!a.path("enabled").asBoolean() || s.parentSectionId() != null || s.items() != null && !s.items().isEmpty()
            || s.actionCandidates().size() != 1) return false;
        ActionCandidate c = s.actionCandidates().getFirst();
        return ids.add(c.candidateId()) && c.domName() == null && a.path("actionId").asText().equals(c.domId())
            && c.element() == PreparationAnalysisRequest.FormElement.BUTTON && c.control() == PreparationAnalysisRequest.FormControl.BUTTON
            && c.visibility() == PreparationAnalysisRequest.Visibility.VISIBLE && !Boolean.TRUE.equals(c.disabled())
            && !Boolean.TRUE.equals(c.inert()) && !Boolean.TRUE.equals(c.readonly());
    }

    public static boolean fields(JsonNode a, FieldsAnalysisRequest.Section s, Set<String> ids, FieldsAnalysisRequest request) {
        if (!a.path("enabled").asBoolean() || s.parentSectionId() != null || s.items() != null && !s.items().isEmpty()
            || s.fields().size() < 2 || s.fields().size() > 3) return false;
        HashSet<String> names = new HashSet<String>();
        for (FieldCandidate c : s.fields()) {
            JsonNode f = StreamSupport.stream(a.path("fields").spliterator(), false)
                .filter(n -> n.path("name").asText().equals(c.domName()))
                .findFirst()
                .orElse(null);
            if (f == null || !names.add(c.domName()) || !ids.add(c.candidateId()) || !c.domName().equals(c.domId())
                || c.element() != FieldsAnalysisRequest.FormElement.INPUT || c.control() != FieldsAnalysisRequest.FormControl.TEXT
                || Boolean.TRUE.equals(c.readonly()) != f.path("readonly").asBoolean()
                || (c.visibility() == FieldsAnalysisRequest.Visibility.HIDDEN) != f.path("hidden").asBoolean()
                || Boolean.TRUE.equals(c.disabled()) || Boolean.TRUE.equals(c.inert())
                || c.semanticContext() != null && c.semanticContext().repeat() != null) return false;
        }
        if (!names.contains(a.path("fields").get(0).path("name").asText())
            || !names.contains(a.path("fields").get(1).path("name").asText())) return false;
        long legacy = request.fieldCandidatesInTraversalOrder().stream()
            .filter(f -> a.path("fields").get(2).path("legacyName").asText().equals(f.domName()))
            .count();
        return s.fields().size() == 3 ? legacy == 0 : legacy == 1;
    }

    private static boolean keys(JsonNode n, Set<String> allowed) {
        if (!n.isObject()) return false;
        Iterator<String> it = n.fieldNames();
        while (it.hasNext()) if (!allowed.contains(it.next())) return false;
        return true;
    }

    private static boolean text(JsonNode n) { return n.isTextual() && !n.asText().isBlank() && n.asText().length() <= 500; }

    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid staged address contract");
    }
}
