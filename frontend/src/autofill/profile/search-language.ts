import type { Profile } from "../../profile/model";
import { resolveValueBinding } from "./value-binding";

const LANGUAGE_TEST_NAME = "languages.languageTest.testName";
const LANGUAGE_TEST_LANGUAGE = "languages.languageTest.language";

/**
 * Language ("영어") stored on the same entry as the searched exam name. Local
 * evidence for exams a site lists once per language; never sent to the
 * backend. Every other field, and an entry without a language, yields
 * undefined.
 */
export function languageTestSearchLanguage(
  profile: Profile,
  profileFieldKey: string | undefined,
  itemIndex: number | undefined,
): string | undefined {
  if (profileFieldKey !== LANGUAGE_TEST_NAME) return undefined;
  const language = resolveValueBinding(
    profile,
    { type: "DIRECT", profileFieldKey: LANGUAGE_TEST_LANGUAGE },
    itemIndex,
  );
  return language.status === "resolved" ? language.value : undefined;
}
