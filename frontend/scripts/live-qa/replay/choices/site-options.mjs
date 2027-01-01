// 저장본의 지원서 양식에서 고르는 칸의 이름과 선택지를 읽는다. 확장의 칸 정의는 쓰지 않는다.
const text = (element) => element.textContent.replace(/\s+/g, " ").trim();

function collector() {
  const lists = {};
  return {
    lists,
    put(name, labels) {
      if (labels.length)
        lists[name] = [...new Set([...(lists[name] ?? []), ...labels])];
    },
  };
}

const MRS2_SUFFIX = {
  handicapContentsList: " 유형",
  handicapGradeList: " 정도",
  patriotRateCodeList: " 비율",
  majorCategoryCodeList: " 계열",
  majorTypeCodeList: " 구분",
};
/** 정의에는 없고 화면 틀에만 있는 단추. 항목 이름은 정의의 이름과 같다. */
const MRS2_RADIOS = {
  성별: "genderFlag",
  보훈여부: "patriot.patriotYn",
  장애여부: "handicap.handicapYn",
};

function hplaceMrs2(snapshots, company) {
  const { lists, put } = collector();
  const { defs } = JSON.parse(
    snapshots.text("hplace-mrs2", company, "definition.json"),
  );
  const template = snapshots
    .text(
      "hplace-mrs2",
      "shared",
      "assets",
      "resources-2.0.3a__mrs2__release__js__applicant__writeResume__writeResumeTemplate.js",
    )
    .replace(/\\u([0-9A-F]{4})/gi, (_, code) =>
      String.fromCharCode(parseInt(code, 16)),
    );
  const radio = (name) =>
    [
      ...template.matchAll(
        new RegExp(
          `name=\\\\"${name}\\\\" value[^]*?class=\\\\"label\\\\">([^<]+)<`,
          "g",
        ),
      ),
    ].map((match) => match[1]);
  const walk = (items) => {
    for (const item of items ?? []) {
      const name = item.customItemName || item.codeName;
      if (MRS2_RADIOS[name]) put(name, radio(MRS2_RADIOS[name]));
      const found = Object.entries(item).flatMap(([key, value]) => {
        const label =
          key !== "items" &&
          Array.isArray(value) &&
          ["codeName", "name", "codeContents", "recruitCodeName"].find(
            (id) => typeof value[0]?.[id] === "string",
          );
        return label ? [[key, value.map((option) => option[label])]] : [];
      });
      for (const [key, labels] of found)
        put(
          name +
            (MRS2_SUFFIX[key] ??
              (key === "daytimeTypeCodeList" && found.length > 1
                ? " 주야간"
                : "")),
          labels,
        );
      walk(item.items);
    }
  };
  for (const step of ["1", "2", "3"])
    walk(defs[step].STEP.items ?? defs[step].STEP);
  return lists;
}

function hplaceV1(snapshots, company) {
  const { lists, put } = collector();
  const walk = (node, path) => {
    if (!node || typeof node !== "object") return;
    const here =
      node.title && "itemType" in node ? [...path, node.title] : path;
    const options = node.singleSelectQuestion?.contentList ?? [];
    const label = ["content", "title", "name", "label", "text"].find(
      (id) => typeof options[0]?.[id] === "string",
    );
    // 단계와 구역 이름은 뺀다.
    if (label)
      put(
        here.slice(2).join(" > "),
        options.map((option) => option[label]),
      );
    for (const value of Object.values(node)) walk(value, here);
  };
  for (const step of [1, 2, 3])
    walk(
      JSON.parse(
        snapshots.text(
          "hplace-v1",
          company,
          "definition",
          `recruit-notice_resume_item_${step}.json`,
        ),
      ),
      [],
    );
  return lists;
}

function lotte(snapshots, company) {
  const { lists, put } = collector();
  const page = new DOMParser().parseFromString(
    snapshots.text("lotte", company, "definition", "detail.html"),
    "text/html",
  );
  for (const select of page.querySelectorAll("select"))
    // 안내 문구는 값이 비었거나 글자와 같다.
    put(
      select.title || select.name || select.id,
      [...select.options]
        .filter((option) => option.value && option.value !== text(option))
        .map(text),
    );
  // 잠긴 단추는 사용자도 고를 수 없다.
  for (const input of page.querySelectorAll(
    '[type="radio"]:not([disabled]), [type="checkbox"]:not([disabled])',
  )) {
    const label =
      page.querySelector(`label[for="${input.id}"]`) ??
      input.parentElement.querySelector("label");
    if (label) put(input.name.replace(/\d+$/, ""), [text(label)]);
  }
  return lists;
}

function careerlinkControls(snapshots, company) {
  const controls = [];
  // 정의 안에 글자로 들어 있는 정의도 읽는다. 괄호로 시작하는 안내 문구는 정의가 아니다.
  const nested = (value) => {
    if (typeof value !== "string" || !/^[[{]/.test(value)) return value;
    try {
      return JSON.parse(value);
    } catch {
      return undefined;
    }
  };
  const walk = (node) => {
    if (!node || typeof node !== "object") return;
    if (node.formCd && node.useYn === "Y")
      controls.push({
        ...node,
        name: `${node.formGrpCd}.${node.formCd}`,
        options:
          typeof node.optList === "string" && node.optList
            ? JSON.parse(node.optList)
            : (node.optList ?? []),
      });
    for (const value of Object.values(node)) walk(nested(value));
  };
  walk(JSON.parse(snapshots.text("careerlink", company, "definition.json")));
  return controls;
}

function careerlink(snapshots, company) {
  const { lists, put } = collector();
  for (const { name, options, formType, titl } of careerlinkControls(
    snapshots,
    company,
  )) {
    const groups = Array.isArray(options[0]) ? options : [options];
    groups.forEach((group, i) =>
      put(
        groups.length > 1 ? `${name}[${i}]` : name,
        group
          .filter(({ cdNm, useYn = "Y" }) => cdNm && useYn === "Y")
          .map(({ cdNm }) => cdNm.trim()),
      ),
    );
    if (formType === "Checkbox") put(name, [titl]);
    if (/^AddPnt\w+_Custom$/.test(formType)) put(`${name} 묶음`, ["대상"]);
  }
  return lists;
}

/** 비어 있으면 입력 창이 저장되지 않는 칸. 확장이 채우지 못하면 이름을 알린다. */
export const careerlinkRequired = (snapshots, company) =>
  new Set(
    careerlinkControls(snapshots, company)
      .filter(({ mndrYn }) => mndrYn === "Y")
      .map(({ name }) => name),
  );

/** 공통 목록은 모든 회사가 같이 쓴다. 화면 코드에 직접 적힌 목록은 `static.json`에 있다. */
function samsung(snapshots) {
  const { lists, put } = collector();
  const shared = ["samsung", "shared"];
  const fixed = JSON.parse(snapshots.text(...shared, "lists", "static.json"));
  const table = JSON.parse(snapshots.text(...shared, "lists.json"));
  const names = (rows) =>
    rows.filter(({ code }) => code !== "").map(({ codenm }) => codenm);
  const saved = (name, parent) => {
    const list = table.find((entry) => entry.name === name);
    const { file } = parent ? list.files[parent] : list;
    return names(JSON.parse(snapshots.text(...shared, file)));
  };
  for (const [title, name, parent] of [
    ["현재 상태", "grpcd=RC170"],
    ["장애 여부", "cvid=disabledCode"],
    ["장애정도", "grpcd=HA641"],
    ["보훈구분", "cvid=vertCode"],
    ["고등학교 졸업구분", "grpcd=RC320"],
    ["병역구분", "grpcd=HA503"],
    ["학력 졸업구분", "cvid=schlgradcd", "5"],
    ["학력 학교소재국가", "cvid=schl5area"],
    ["학력 전공계열", "grpcd=RC120"],
    ["학력 학위구분", "grpcd=RC380"],
  ])
    put(title, saved(name, parent));
  for (const [title, name] of [
    ["최종학력", "education"],
    ["병역사항", "military"],
    ["군별구분", "militaryBranch"],
    ["제대계급", "militaryRank"],
    ["학력 학력", "schlcarr"],
    ["경력 현재 근무여부", "inofficeyn"],
    ["어학 응시장소", "flexareacd"],
    ["활동구분", "actcd"],
    ["기타 학교 소재지", "schoolRegion"],
  ])
    put(title, names(fixed[name]));
  return lists;
}

export const siteOptions = { hplaceMrs2, hplaceV1, lotte, careerlink, samsung };
