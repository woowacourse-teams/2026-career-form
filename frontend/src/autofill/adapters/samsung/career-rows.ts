import type { ProfileEntry } from "../../../profile/model";
import { EMPLOYMENT_STATUS_SYNONYMS } from "../../../profile/standard-values";
import { companyQuery, sameCompany } from "./names";
import { chooseFromSearch, typeOther } from "./search";
import { selectMenu } from "./select";
import {
  chooseIn,
  selectIn,
  writeIn,
  writeMonthIn,
  type SamsungTable,
} from "./table";

/** 이름이 같은 회사가 둘 이상이면 고르지 않고, 하나도 없을 때만 기타로 이름을 적는다. */
async function writeCompany(
  input: HTMLInputElement,
  company: string,
  current: () => boolean,
): Promise<void> {
  let found: number | undefined;
  await chooseFromSearch(
    input,
    [companyQuery(company)],
    (names) => {
      const same = names.filter((name) => sameCompany(name, company));
      found = same.length;
      return same.length === 1 ? same[0] : undefined;
    },
    current,
  );
  if (found === 0) await typeOther(input, company, current);
}

async function fillRow(
  row: HTMLElement,
  values: ProfileEntry["values"],
  current: () => boolean,
): Promise<void> {
  const company = values.companyName?.trim();
  if (company)
    await writeCompany(
      row.querySelector<HTMLInputElement>('input[name="wpcd"]')!,
      company,
      current,
    );
  const status = (values.employmentStatus ?? "").replace(/\s+/g, "");
  const working = EMPLOYMENT_STATUS_SYNONYMS.재직중.includes(status);
  const left = EMPLOYMENT_STATUS_SYNONYMS.퇴직.includes(status);
  // 고르면 사이트가 퇴사일을 비우거나, 재직중일 때 이번 달을 넣고 잠근다.
  await chooseIn(
    row,
    "inoffice",
    working ? "예" : left ? "아니요" : undefined,
    current,
  );
  await writeMonthIn(row, "carrym1", values.startDate, current);
  await writeMonthIn(row, "carrym2", values.endDate, current);
  await writeIn(row, "deptnm", values.department, current);
  await writeIn(row, "carrdescs", values.responsibilities, current);
}

export const careerTable: SamsungTable = {
  title: "경력",
  form: "#careersForm",
  addButton: "#addCareersBtn",
  ready: (row) => !!selectMenu(selectIn(row, "inoffice")!),
  rows: ({ careers }) => ({
    rows: careers.map(({ values }) => ({
      name: values.companyName?.trim() || "이름 없는 항목",
      fill: (row, current) => fillRow(row, values, current),
    })),
    issues: [],
  }),
};
