import type { Profile } from "../../../profile/model";

/** 칸 하나의 위치와 쓰는 방법. 단계마다 명세가 따로 있다. */
export interface SamsungSpec {
  key: string;
  selector: string;
  /**
   * `address`와 `search`는 검색해서 고르는 칸, `locked`는 주소 검색이 채우는 잠긴 칸이다.
   */
  kind: "text" | "select" | "address" | "locked" | "search";
  label: string;
  /** 서버가 이 연결로 답할 때만 쓴다. */
  binding:
    | { recipe: string; profile?: string }
    | {
        profile: string;
        fallback?: string;
        /** 이 칸의 값이 `value`이면 `profile`보다 먼저 쓴다. */
        instead?: { profile: string; value: string };
      };
  /** 다른 칸을 먼저 쓴 뒤에만 쓸 수 있는 칸. */
  second?: true;
  /** 프로필 값을 화면에 쓰는 표기로. 없으면 그대로 쓰고, undefined면 쓰지 않는다. */
  target?(value: string): string | undefined;
  /** 화면이 표기를 바꾸는 칸의 비교. */
  same?(shown: string, target: string, profile?: Profile): boolean;
  /** `search` 칸의 검색어. */
  queries?(value: string): string[];
}
