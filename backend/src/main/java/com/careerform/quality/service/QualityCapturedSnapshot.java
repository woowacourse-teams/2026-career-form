package com.careerform.quality.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.RepeatContext;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.SemanticContext;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.SemanticLabel;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.FieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.common.masking.ProviderSemanticSanitizer.SafeLabel;
import com.careerform.formanalysis.common.masking.ProviderSemanticSanitizer;
import com.careerform.quality.domain.QualityDigest;
import com.careerform.quality.exception.QualityAdmissionException;
import com.careerform.quality.service.QualityProjection.Baseline;
import com.careerform.quality.service.QualityProjection.Snapshot;

public record QualityCapturedSnapshot(
    String snapshot,
    String responseSnapshot,
    String host,
    List<Section> sections,
    List<Match> matches
) {
    public QualityCapturedSnapshot {
        sections = List.copyOf(sections);
        matches = List.copyOf(matches);
    }

    @Override public String toString() { return "QualityCapturedSnapshot[redacted]"; }

    public record Section(String id, String parent, List<Field> fields, List<List<Field>> items) {
        public Section {
            fields = List.copyOf(fields);
            items = items.stream().map(List::copyOf).toList();
        }
    }

    public record Field(
        String id,
        String element,
        String control,
        String visibility,
        boolean disabled,
        boolean readonly,
        boolean inert,
        int options,
        Semantic semantic
    ) { }

    public record Semantic(
        String inputType,
        String inputMode,
        String autocomplete,
        boolean required,
        boolean multiple,
        Integer maxLength,
        List<String> words,
        String group,
        Integer row,
        Integer rows
    ) {
        public Semantic {
            words = List.copyOf(words);
        }
    }

    public record Match(String id, boolean matched, boolean ready) { }

    public static QualityCapturedSnapshot from(
        FieldsAnalysisRequest request,
        FieldsAnalysisResponse response,
        QualityCaptureBudget budget
    ) {
        String snapshot = budget.text(request.snapshotId(), 128);
        String responseSnapshot = budget.text(response.snapshotId(), 128);
        String host = budget.text(request.site().host(), 253);
        ArrayList<Section> sections = new ArrayList<Section>();
        for (FieldsAnalysisRequest.Section section : request.sections()) {
            budget.retain(256);
            String id = budget.text(section.sectionId(), 128);
            String parent = budget.text(section.parentSectionId(), 128);
            List<Field> fields = capture(section.fields(), budget);
            ArrayList<List<Field>> items = new ArrayList<List<Field>>();
            if (section.items() != null) {
                for (Item item : section.items()) {
                    budget.retain(128);
                    items.add(capture(item.fields(), budget));
                }
            }
            sections.add(new Section(id, parent, fields, items));
        }
        ArrayList<Match> matches = new ArrayList<Match>();
        for (FieldAnalysis field : response.fields()) {
            budget.retain(128);
            String id = budget.text(field.candidateId(), 128);
            boolean matched = field instanceof MatchedFieldAnalysis;
            boolean ready = field instanceof MatchedFieldAnalysis analysis
                && analysis.interactionStatus() == InteractionStatus.READY && analysis.writePlan() != null;
            matches.add(new Match(id, matched, ready));
        }
        return new QualityCapturedSnapshot(snapshot, responseSnapshot, host, sections, matches);
    }

    private static List<Field> capture(List<FieldCandidate> source, QualityCaptureBudget budget) {
        ArrayList<Field> fields = new ArrayList<Field>();
        for (FieldCandidate field : source) {
            budget.retain(1024);
            String id = budget.text(field.candidateId(), 128);
            SemanticContext context = field.semanticContext();
            Semantic semantic = null;
            if (context != null) {
                budget.retain(512);
                if (context.labels() != null) {
                    if (context.labels().size() > 8) { throw new QualityAdmissionException(413); }
                    for (SemanticLabel label : context.labels()) { budget.text(label.text(), 120); }
                }
                List<SafeLabel> safe = ProviderSemanticSanitizer.sanitizeFields(context.labels());
                List<String> words = safe == null ? List.<String>of() : safe.stream()
                    .map(SafeLabel::text).map(word -> budget.text(word, 1024)).toList();
                RepeatContext repeat = context.repeat();
                semantic = new Semantic(name(context.inputType()), name(context.inputMode()), name(context.autocomplete()),
                    Boolean.TRUE.equals(context.required()), Boolean.TRUE.equals(context.multiple()), context.maxLength(), words,
                    repeat == null ? null : budget.text(repeat.groupId(), 128), repeat == null ? null : repeat.rowIndex(),
                    repeat == null ? null : repeat.rowCount());
            }
            fields.add(new Field(id, name(field.element()), name(field.control()), name(field.visibility()),
                Boolean.TRUE.equals(field.disabled()), Boolean.TRUE.equals(field.readonly()), Boolean.TRUE.equals(field.inert()),
                field.options() == null ? 0 : field.options().size(), semantic));
        }
        return List.copyOf(fields);
    }

    public Snapshot project() {
        if (!snapshot.equals(responseSnapshot)) { throw new IllegalArgumentException("관측 snapshot이 일치하지 않습니다"); }
        List<Field> source = sections.stream()
            .flatMap(section -> Stream.concat(section.fields().stream(), section.items().stream().flatMap(List::stream))).toList();
        List<String> identities = source.stream().map(Field::id).toList();
        if (identities.stream().distinct().count() != identities.size()
            || matches.stream().anyMatch(match -> !identities.contains(match.id()))) {
            throw new IllegalArgumentException("관측 후보 소속이 일치하지 않습니다");
        }
        Map<String, Match> matched =
            matches.stream().filter(Match::matched).collect(Collectors.toUnmodifiableMap(Match::id, match -> match));
        List<String> repeatGroups = source.stream().map(Field::semantic).filter(Objects::nonNull)
            .map(Semantic::group).filter(Objects::nonNull).distinct().toList();
        List<String> sectionIds = sections.stream().map(Section::id).toList();
        ArrayList<String> shapes = new ArrayList<String>();
        for (int index = 0; index < sections.size(); index++) {
            Section section = sections.get(index);
            shapes.add("section:" + index + ":parent:" + sectionIds.indexOf(section.parent()));
            section.fields().forEach(field -> shapes.add(shape(field, repeatGroups)));
            for (int item = 0; item < section.items().size(); item++) {
                shapes.add("item:" + item);
                section.items().get(item).forEach(field -> shapes.add(shape(field, repeatGroups)));
            }
        }
        List<QualityProjection.Field> projected = IntStream.range(0, source.size()).mapToObj(index -> {
            Field field = source.get(index);
            Match match = matched.get(field.id());
            return QualityProjection.Field.of(QualityDigest.of(snapshot + "|" + field.id()),
                Integer.toString(index),
                field.control(), match != null, visible(field) && match != null && match.ready());
        }).toList();
        return Snapshot.of(QualityDigest.of(snapshot), host.toLowerCase(Locale.ROOT),
            QualityDigest.of("quality-structure-v1|" + String.join("|", shapes)), projected,
            Baseline.of(source.size(), source.stream().allMatch(field -> visible(field)
                && (field.semantic() == null || field.semantic().group() == null || Integer.valueOf(1).equals(field.semantic().rows())))));
    }

    private static String shape(Field field, List<String> groups) {
        Semantic context = field.semantic();
        String semantic =
            context == null ? "" : context.inputType() + ":" + context.inputMode() + ":" + context.autocomplete()
            + ":" + context.required() + ":" + context.multiple() + ":" + context.maxLength() + ":"
            + context.words().stream().distinct().sorted().toList() + ":"
            + (context.group() == null ? "" : groups.indexOf(context.group()) + ":" + context.row() + ":" + context.rows());
        return field.element() + ":" + field.control() + ":" + field.visibility() + ":" + field.disabled() + ":" + field.readonly()
            + ":" + field.inert() + ":" + field.options() + ":" + semantic;
    }

    private static boolean visible(Field field) { return "VISIBLE".equals(field.visibility()) && !field.disabled() && !field.inert(); }

    private static String name(Enum<?> value) { return value == null ? "null" : value.name(); }
}
