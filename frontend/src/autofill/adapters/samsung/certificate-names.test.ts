import { expect, it } from "vitest";
import { pickCertificate, pickExam, pickGrade } from "./certificate-names";

const opic = ["OPIc", "OPIc(중국어)", "OPIc(일본어)"];
it.each([
  ["OPIC", "영어", opic, "OPIc"],
  ["OPIc", "중국어", opic, "OPIc(중국어)"],
  ["OPIc", "독일어", opic, undefined],
  ["토익스피킹", "영어", ["Toeic-Speaking Test"], "Toeic-Speaking Test"],
  ["TOEIC", "영어", ["Toeic-Speaking Test", "TOEIC", "TOEIC Bridge"], "TOEIC"],
  ["TOEFL", "영어", ["TOEFL(IBT)", "TOEFL(PBT)"], undefined],
  ["JLPT", "일본어", ["JLPT(일본어능력시험)"], "JLPT(일본어능력시험)"],
])("picks the exam %s in %s", (exam, language, names, expected) => {
  expect(pickExam(names, exam, language)).toBe(expected);
});

it.each([
  ["OPIc", "IH", "Intermediate High"],
  ["OPIc", "IM2", "Intermediate Mid 2"],
  ["OPIc", "Intermediate Mid", "Intermediate Mid"],
  ["OPIc", "AH", undefined],
])("picks the grade of %s %s", (exam, grade, expected) => {
  const labels = [
    "Intermediate High",
    "Intermediate Mid",
    "Intermediate Mid 2",
  ];
  expect(pickGrade(labels, exam, grade)).toBe(expected);
});

it.each([
  [
    "네트워크관리사2급",
    "2급",
    ["네트워크관리사", "네트워크관리사 1급"],
    "네트워크관리사",
  ],
  [
    "네트워크관리사",
    "1급",
    ["네트워크관리사", "네트워크관리사 1급"],
    "네트워크관리사 1급",
  ],
  ["SQLD(SQL개발자)", "", ["SQL개발자(SQLD)"], "SQL개발자(SQLD)"],
  [
    "정보처리기사",
    "기사",
    ["정보처리기사", "정보처리산업기사"],
    "정보처리기사",
  ],
  [
    "기술신용평가사",
    "",
    ["기술신용평가사(1급)", "기술신용평가사(2급)"],
    undefined,
  ],
])("picks the certificate %s %s", (name, grade, names, expected) => {
  expect(pickCertificate(names, name, grade)).toBe(expected);
});
