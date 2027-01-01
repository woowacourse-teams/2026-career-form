import type { ProfileEntry } from "../../../profile/model";
import { standardValueLabel } from "../../../profile/standard-values";
import { v1Text } from "../hplace/v1-dialog";
import { waitFor } from "../hplace/v1-basic-write";
import {
  certificateQueries,
  examNames,
  pickCertificate,
  pickExam,
  pickGrade,
} from "./certificate-names";
import { chooseFromSearch } from "./search";
import { selectMenu } from "./select";
import { chooseIn, selectIn, writeIn, type SamsungTable } from "./table";

type Values = ProfileEntry["values"];

const inputIn = (row: Element, name: string) =>
  row.querySelector<HTMLInputElement>(`input[name="${name}"]`)!;
const ready = (row: HTMLElement) => !!row.querySelector(".hasDatepicker");

/** 등급이 없는 시험은 이것을 골라야 점수를 적을 수 있다. */
const noGrade = "해당없음";

/** 시험을 바꾸면 등급 목록이 바뀌고 점수가 지워지므로 차례를 지킨다. */
async function fillExam(
  row: HTMLElement,
  values: Values,
  current: () => boolean,
): Promise<void> {
  const exam = values.testName?.trim();
  const grade = values.grade?.trim() ?? "";
  const language = values.language?.trim() ?? "";
  if (
    exam &&
    (await chooseFromSearch(
      inputIn(row, "flexamcd"),
      examNames(exam),
      (names) =>
        pickExam(names, exam, standardValueLabel(language) ?? language),
      current,
    ))
  ) {
    const labels = () =>
      [...(selectIn(row, "flexgrdcd")?.options ?? [])]
        .filter((option) => option.value)
        .map(v1Text);
    await waitFor(() => labels().length > 0, current, 5000);
    const scored = /^\d+(?:\.\d+)?$/.test(grade);
    await chooseIn(
      row,
      "flexgrdcd",
      scored ? noGrade : pickGrade(labels(), exam, grade),
      current,
    );
    if (scored && labels().includes(noGrade))
      await writeIn(row, "flexampt1", grade, current);
  }
  await writeIn(row, "flexamdt", values.acquisitionDate, current);
  await writeIn(row, "flexid", values.registrationNo, current);
}

async function fillCertificate(
  row: HTMLElement,
  values: Values,
  current: () => boolean,
): Promise<void> {
  const name = values.name?.trim();
  const grade = values.grade?.trim() ?? "";
  if (name)
    await chooseFromSearch(
      inputIn(row, "qlfcd"),
      certificateQueries(name, grade),
      (names) => pickCertificate(names, name, grade),
      current,
    );
  if (grade)
    await chooseFromSearch(
      inputIn(row, "qlfgrdcd"),
      [grade],
      (names) => names.find((shown) => shown === grade),
      current,
    );
  await writeIn(row, "flexamdt", values.acquisitionDate, current);
  await writeIn(row, "qlfid", values.registrationNo, current);
  await writeIn(row, "issueorg", values.issuer, current);
}

export const examTable: SamsungTable = {
  title: "어학",
  form: "#bl_flpts",
  addButton: "#addFlptsBtn",
  ready: (row) =>
    ready(row) &&
    ["flexgrdcd", "flexareacd"].every(
      (name) => !!selectMenu(selectIn(row, name)!),
    ),
  rows: ({ languages }) => ({
    rows: languages
      .filter(({ sectionId }) => sectionId === "languageTest")
      .map(({ values }) => ({
        name: values.testName?.trim() || "이름 없는 항목",
        fill: (row, current) => fillExam(row, values, current),
      })),
    issues: [],
  }),
};

export const certificateTable: SamsungTable = {
  title: "자격증",
  form: "#etcForm",
  addButton: "#addEtcBtn",
  ready,
  rows: ({ certifications }) => ({
    rows: certifications.map(({ values }) => ({
      name: values.name?.trim() || "이름 없는 항목",
      fill: (row, current) => fillCertificate(row, values, current),
    })),
    issues: [],
  }),
};
