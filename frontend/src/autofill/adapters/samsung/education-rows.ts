import type { Profile, ProfileEntry } from "../../../profile/model";
import {
  kindOfEntry,
  type EducationRowKind,
} from "../../profile/education-row-kind";
import { universityAdditionalMajors } from "../../profile/university-additional-majors";
import { waitFor } from "../hplace/v1-basic-write";
import type { EntryIssue } from "../workflow";
import majorGroups from "./major-groups.json";
import {
  majorQueries,
  pickMajor,
  schoolQueries,
  schoolRegion,
  shortSchool,
} from "./names";
import { chooseFromSearch } from "./search";
import { selectMenu } from "./select";
import {
  chooseIn,
  selectIn,
  writeMonthIn,
  type SamsungRow,
  type SamsungTable,
} from "./table";

const title = "학력";
const degrees: Partial<Record<EducationRowKind, string>> = {
  JUNIOR_COLLEGE: "전문학사",
  UNIVERSITY: "학사",
  MASTER: "석사",
  DOCTOR: "박사",
};
/** 재학중과 휴학은 화면에 같은 뜻의 선택지가 없다. */
const graduations: Readonly<Record<string, string>> = {
  졸업: "졸업",
  졸업예정: "졸업 예정",
  수료: "수료",
  중퇴: "중퇴",
};

/** 표의 줄 하나. 대학교 하나가 주전공과 복수전공, 부전공의 줄로 나뉜다. */
interface EducationRow {
  values: ProfileEntry["values"];
  degree: string;
  major: string;
  majorType: string;
}

function rowsOf(profile: Profile): ReturnType<SamsungTable["rows"]> {
  const rows: SamsungRow[] = [];
  const issues: EntryIssue[] = [];
  for (const entry of profile.education) {
    if (entry.sectionId === "highSchool") continue;
    const { values } = entry;
    const degree = degrees[kindOfEntry(entry) ?? "HIGH_SCHOOL"];
    const extra = universityAdditionalMajors(values);
    if (!degree || !extra)
      issues.push({
        section: title,
        entry: values.schoolName?.trim() || "이름 없는 항목",
        reason: degree
          ? "프로필의 복수전공·부전공 여부와 이름이 맞지 않아 주전공만 넣었어요."
          : "학사, 석사, 박사 중 하나로 정할 수 없어 넣지 않았어요.",
      });
    if (!degree) continue;
    rows.push(
      ...[
        { name: values.majorName?.trim() ?? "", classification: "주전공" },
        ...(extra ?? []),
      ].map(({ name, classification }): SamsungRow => ({
        name: values.schoolName?.trim() || "이름 없는 항목",
        fill: (row, current) =>
          fillRow(
            row,
            { values, degree, major: name, majorType: classification },
            current,
          ),
      })),
    );
  }
  return { rows, issues };
}

const groupOf = (major: string) =>
  Object.entries(majorGroups).find(([, majors]) => majors.includes(major))?.[0];

/** 사이트가 졸업구분에 맞춰 받는 달을 바꾸는 데 걸리는 시간. */
const graduationMs = 200;

/** 학력을 바꾸면 학교가 지워지므로 차례를 지킨다. */
async function fillRow(
  row: HTMLElement,
  { values, degree, major, majorType }: EducationRow,
  current: () => boolean,
): Promise<void> {
  const input = (name: string) =>
    row.querySelector<HTMLInputElement>(`input[name="${name}"]`)!;
  await chooseIn(row, "schlcarr", degree, current);
  const region = schoolRegion(values.schoolRegion);
  const place = ["광주", "전남"].includes(region) ? "전남광주" : region;
  await chooseIn(row, "schllocctry", place && `대한민국(${place})`, current);
  const school = values.schoolName?.trim();
  if (school)
    await chooseFromSearch(
      input("schlcd"),
      schoolQueries(school),
      (names) => {
        const same = names.filter(
          (name) => shortSchool(name) === shortSchool(school),
        );
        return same.length === 1 ? same[0] : undefined;
      },
      current,
    );
  await chooseIn(
    row,
    "grad",
    graduations[values.completionStatus?.trim() ?? ""],
    current,
  );
  const settled = Date.now() + graduationMs;
  if (
    major &&
    (await chooseFromSearch(
      input("majCd"),
      majorQueries(major),
      (names) => pickMajor(names, major),
      current,
    ))
  )
    await chooseIn(
      row,
      "majgrp",
      groupOf(input("majCd").value.trim()),
      current,
    );
  await waitFor(() => Date.now() >= settled, current);
  await writeMonthIn(row, "term_start", values.startDate, current);
  await writeMonthIn(row, "term_end", values.endDate, current);
  await chooseIn(row, "adtype", majorType, current);
}

export const educationTable: SamsungTable = {
  title,
  form: "#educationForm",
  addButton: "#addEducationBtn",
  // 사이트는 새 줄의 목록을 모두 받은 뒤에야 학력에 맞는 졸업구분을 불러온다.
  ready: (row) =>
    ["schllocctry", "majgrp", "adtype"].every(
      (name) => (selectIn(row, name)?.options.length ?? 0) > 1,
    ) && !!selectMenu(selectIn(row, "schlcarr")!),
  rows: rowsOf,
};
