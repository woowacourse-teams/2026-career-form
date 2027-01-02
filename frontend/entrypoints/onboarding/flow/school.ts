import type { Profile, ProfileIdentity } from "../../../src/profile/model";

// Highest first, so a returning reader sees the last school they saved.
export const SCHOOLS = [
  ["graduateSchool", "대학원"],
  ["university", "대학교"],
  ["highSchool", "고등학교"],
] as const;
export type SchoolKind = (typeof SCHOOLS)[number][0];
export interface School {
  kind: SchoolKind;
  name: string;
  identity?: ProfileIdentity;
}

export function schoolOf(profile: Profile, kind: SchoolKind): School {
  const entry = profile.education.find(({ sectionId }) => sectionId === kind);
  return {
    kind,
    name: entry?.values.schoolName ?? "",
    identity: entry?.identity,
  };
}
export function lastSchool(profile: Profile): School {
  const saved = SCHOOLS.find(([kind]) => schoolOf(profile, kind).name);
  return schoolOf(profile, saved?.[0] ?? "university");
}

/** Puts the school into its section's first entry, adding one if needed. */
export function withSchool(profile: Profile, school: School): Profile {
  const { kind, name } = school;
  const before = schoolOf(profile, kind);
  if (before.name === name && before.identity === school.identity)
    return profile;
  const identity: ProfileIdentity = school.identity ?? {
    status: "manual",
    originalText: name,
  };
  const index = profile.education.findIndex(
    ({ sectionId }) => sectionId === kind,
  );
  const entry = profile.education[index] ?? {
    id: crypto.randomUUID(),
    sectionId: kind,
    values: {},
  };
  const next = {
    ...entry,
    values: { ...entry.values, schoolName: name },
    identity,
  };
  return {
    ...profile,
    education:
      index < 0
        ? [...profile.education, next]
        : profile.education.with(index, next),
  };
}
