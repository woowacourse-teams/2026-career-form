import { describe, expect, it, vi } from "vitest";

import { createAnalyticsMessageHandler } from "./background-analytics";

function collector(key = "test-project") {
  const payloads: unknown[] = [];
  const values: Record<string, unknown> = {};
  let writes = 0;
  const handle = createAnalyticsMessageHandler({
    key,
    storage: {
      get: async () => ({ ...values }),
      set: async (items) => {
        writes += 1;
        Object.assign(values, items);
      },
    },
    fetch: async (_input, init) => {
      payloads.push(JSON.parse(String(init?.body)));
      return new Response("1");
    },
  });
  return { handle, payloads, values, writes: () => writes };
}

describe("analytics background boundary", () => {
  it("keeps only allowlisted properties and a hostname", async () => {
    const { handle, payloads } = collector();

    await handle({
      type: "ANALYTICS_TRACK",
      event: "profile_copy_clicked",
      properties: {
        surface: "in_page_panel",
        page_host: "apply.example.test",
        value: "synthetic-private-value",
        url: "https://apply.example.test/form?token=synthetic",
      },
    });

    expect(payloads).toEqual([
      {
        api_key: "test-project",
        event: "profile_copy_clicked",
        distinct_id: expect.any(String),
        timestamp: expect.any(String),
        properties: {
          surface: "in_page_panel",
          page_host: "apply.example.test",
          $process_person_profile: false,
        },
      },
    ]);
  });

  it.each([
    null,
    { type: "OTHER" },
    {
      type: "ANALYTICS_TRACK",
      event: "private-input",
      properties: { surface: "site" },
    },
    {
      type: "ANALYTICS_TRACK",
      event: "landing_viewed",
      properties: { surface: "private-surface" },
    },
  ])(
    "ignores invalid messages without storing identifiers: %j",
    async (message) => {
      const { handle, payloads, values } = collector();

      await handle(message);

      expect(payloads).toEqual([]);
      expect(values).toEqual({});
    },
  );

  it.each([
    "https://apply.example.test/form",
    "apply.example.test/path",
    "someone@example.test",
    "apply.example.test?token=private",
    "apply.example.test:8080",
  ])("drops non-hostname page_host %s", async (page_host) => {
    const { handle, payloads } = collector();

    await handle({
      type: "ANALYTICS_TRACK",
      event: "profile_copy_clicked",
      properties: { surface: "in_page_panel", page_host },
    });

    expect(payloads).toEqual([
      expect.objectContaining({
        properties: {
          surface: "in_page_panel",
          $process_person_profile: false,
        },
      }),
    ]);
  });

  it("does not include a page host for extension pages", async () => {
    const { handle, payloads } = collector();

    await handle({
      type: "ANALYTICS_TRACK",
      event: "profile_management_clicked",
      properties: { surface: "side_panel", page_host: "apply.example.test" },
    });

    expect(payloads).toEqual([
      expect.objectContaining({
        properties: { surface: "side_panel", $process_person_profile: false },
      }),
    ]);
  });

  it("reuses one persisted identifier for concurrent first events", async () => {
    const { handle, payloads, values, writes } = collector();
    const message = {
      type: "ANALYTICS_TRACK",
      event: "profile_management_clicked",
      properties: { surface: "side_panel" },
    };

    await Promise.all([handle(message), handle(message)]);

    expect(writes()).toBe(1);
    expect(payloads).toHaveLength(2);
    for (const payload of payloads) {
      expect(payload).toEqual(
        expect.objectContaining({ distinct_id: values.analyticsDistinctId }),
      );
    }
  });

  it("never stores or sends anything without a project key", async () => {
    const { handle, payloads, values } = collector("");

    await handle({
      type: "ANALYTICS_TRACK",
      event: "landing_viewed",
      properties: { surface: "site" },
    });

    expect(payloads).toEqual([]);
    expect(values).toEqual({});
  });
});

const firstView = {
  type: "ANALYTICS_TRACK",
  event: "onboarding_first_viewed",
  properties: {
    surface: "extension_onboarding",
    email: "private@example.test",
  },
};
function firstCollector() {
  const values: Record<string, unknown> = {};
  const payloads: Record<string, unknown>[] = [];
  let reject = false;
  const options = {
    key: "test-project",
    storage: {
      get: async () => ({ ...values }),
      set: async (items: Record<string, unknown>) => {
        Object.assign(values, items);
      },
    },
    fetch: async (_input: RequestInfo | URL, init?: RequestInit) => {
      payloads.push(JSON.parse(String(init?.body)));
      return new Response("", { status: reject ? 503 : 200 });
    },
  };
  return {
    options,
    values,
    payloads,
    reject: (value: boolean) => {
      reject = value;
    },
  };
}
it.each(["onboarding_first_viewed", "profile_first_saved"])(
  "deduplicates %s across concurrent messages and restarts",
  async (event) => {
    const { options, values, payloads } = firstCollector();
    const handle = createAnalyticsMessageHandler(options);
    await Promise.all([
      handle({ ...firstView, event }),
      handle({ ...firstView, event }),
    ]);
    await createAnalyticsMessageHandler(options)({ ...firstView, event });
    expect(payloads).toEqual([
      expect.objectContaining({
        event,
        distinct_id: values.analyticsDistinctId,
        timestamp: expect.any(String),
        properties: {
          surface: "extension_onboarding",
          $process_person_profile: false,
        },
      }),
    ]);
  },
);
it("retries rejected capture with its original cohort timestamp", async () => {
  const { options, payloads, reject } = firstCollector();
  const clock = vi
    .spyOn(Date, "now")
    .mockReturnValue(Date.parse("2026-01-01T00:00:00Z"));
  try {
    reject(true);
    await createAnalyticsMessageHandler(options)(firstView);
    clock.mockReturnValue(Date.parse("2026-01-02T00:00:00Z"));
    reject(false);
    await createAnalyticsMessageHandler(options)(firstView);
    await createAnalyticsMessageHandler(options)(firstView);
    expect(payloads).toHaveLength(2);
    expect(payloads.map((p) => p.timestamp)).toEqual([
      "2026-01-01T00:00:00.000Z",
      "2026-01-01T00:00:00.000Z",
    ]);
  } finally {
    clock.mockRestore();
  }
});
it("isolates storage failures and never reads storage without a key", async () => {
  let reads = 0;
  const storage = {
    get: async () => {
      reads++;
      throw new Error("unavailable");
    },
    set: async () => {
      throw new Error("unavailable");
    },
  };
  await expect(
    createAnalyticsMessageHandler({ key: " ", storage })(firstView),
  ).resolves.toBeUndefined();
  expect(reads).toBe(0);
  await expect(
    createAnalyticsMessageHandler({ key: "test", storage })(firstView),
  ).resolves.toBeUndefined();
  expect(reads).toBe(1);
});

it("keeps repeatable funnel events and ties first-event deduplication to the installation ID", async () => {
  const { options, values, payloads } = firstCollector();
  values.analyticsDistinctId = "installation-one";
  const handle = createAnalyticsMessageHandler(options);
  await handle(firstView);
  for (const event of [
    "onboarding_step_viewed",
    "onboarding_completed",
    "autofill_open_succeeded",
    "autofill_open_failed",
  ]) {
    await handle({ ...firstView, event });
    await handle({ ...firstView, event });
  }
  values.analyticsDistinctId = "installation-two";
  await handle(firstView);
  expect(payloads).toHaveLength(10);
  expect(
    payloads
      .filter((p) => p.event === "onboarding_first_viewed")
      .map((p) => p.distinct_id),
  ).toEqual(["installation-one", "installation-two"]);
});
it("recovers from an unavailable local store on a later first event", async () => {
  const { options, payloads } = firstCollector();
  let available = false;
  const set = options.storage.set;
  options.storage.set = async (items) => {
    if (!available) throw new Error("storage unavailable");
    await set(items);
  };
  const handle = createAnalyticsMessageHandler(options);
  await expect(handle(firstView)).resolves.toBeUndefined();
  expect(payloads).toHaveLength(0);
  available = true;
  await handle(firstView);
  expect(payloads).toHaveLength(1);
});

it.each(["resume_import_viewed", "resume_import_saved"])(
  "allows repeatable %s while stripping imported data",
  async (event) => {
    const { handle, payloads } = collector();
    for (const surface of ["in_page_panel", "side_panel"]) {
      await handle({
        type: "ANALYTICS_TRACK",
        event,
        properties: {
          surface,
          page_host: "apply.example.test",
          value: "synthetic",
          count: 3,
          profile: { email: "synthetic@example.test" },
          url: "https://apply.example.test/private",
        },
      });
    }
    expect(payloads).toEqual([
      expect.objectContaining({
        event,
        properties: {
          surface: "in_page_panel",
          page_host: "apply.example.test",
          $process_person_profile: false,
        },
      }),
      expect.objectContaining({
        event,
        properties: { surface: "side_panel", $process_person_profile: false },
      }),
    ]);
  },
);

describe("posting notification properties", () => {
  it("keeps posting_id alongside the surface and drops posting contents", async () => {
    const { handle, payloads } = collector();
    await handle({
      type: "ANALYTICS_TRACK",
      event: "posting_notification_shown",
      properties: {
        surface: "notification",
        posting_id: "0123456789abcdef0123456789abcdef",
        company: "synthetic-company",
        link: "https://careers.example.test/jobs/1",
      },
    });
    expect(payloads).toEqual([
      expect.objectContaining({
        event: "posting_notification_shown",
        properties: {
          surface: "notification",
          posting_id: "0123456789abcdef0123456789abcdef",
          $process_person_profile: false,
        },
      }),
    ]);
  });
  it.each(["has space", "x".repeat(65), 42, ""])(
    "drops a posting_id that is not an identifier: %j",
    async (posting_id) => {
      const { handle, payloads } = collector();
      await handle({
        type: "ANALYTICS_TRACK",
        event: "posting_inbox_saved",
        properties: { surface: "options", posting_id },
      });
      expect(payloads).toEqual([
        expect.objectContaining({
          properties: { surface: "options", $process_person_profile: false },
        }),
      ]);
    },
  );
});

describe("notification check and auto-save properties", () => {
  it.each([
    [
      "notification_visibility_answered",
      { surface: "options", answer: "seen" },
      { surface: "options", answer: "seen" },
    ],
    [
      "notification_visibility_answered",
      { surface: "extension_onboarding", answer: "not_seen", company: "x" },
      { surface: "extension_onboarding", answer: "not_seen" },
    ],
    [
      "notification_visibility_answered",
      { surface: "options", answer: "maybe" },
      { surface: "options" },
    ],
    [
      "posting_inbox_saved",
      { surface: "options", posting_id: "a".repeat(32), trigger: "button" },
      { surface: "options", posting_id: "a".repeat(32), trigger: "button" },
    ],
    [
      "posting_notification_saved",
      {
        surface: "notification",
        posting_id: "a".repeat(32),
        trigger: "button",
      },
      {
        surface: "notification",
        posting_id: "a".repeat(32),
        trigger: "button",
      },
    ],
    [
      "posting_notification_saved",
      { surface: "notification", posting_id: "a".repeat(32), trigger: "auto" },
      { surface: "notification", posting_id: "a".repeat(32) },
    ],
    [
      "posting_notification_saved",
      { surface: "notification", posting_id: "a".repeat(32), trigger: "open" },
      { surface: "notification", posting_id: "a".repeat(32) },
    ],
    [
      "notification_test_sent",
      { surface: "extension_onboarding" },
      { surface: "extension_onboarding" },
    ],
  ] as const)(
    "keeps only allowlisted values for %s %j",
    async (event, input, expected) => {
      const { handle, payloads } = collector();
      await handle({ type: "ANALYTICS_TRACK", event, properties: input });
      expect(payloads).toEqual([
        expect.objectContaining({
          event,
          properties: { ...expected, $process_person_profile: false },
        }),
      ]);
    },
  );
});

describe("display delay property and key-less console record", () => {
  it.each([
    [{ delay_ms: 0 }, { delay_ms: 0 }],
    [{ delay_ms: 1234 }, { delay_ms: 1234 }],
    [{ delay_ms: -1 }, {}],
    [{ delay_ms: 12.5 }, {}],
    [{ delay_ms: "12" }, {}],
  ])(
    "keeps only non-negative integer delay_ms: %j",
    async (input, expected) => {
      const { handle, payloads } = collector();
      await handle({
        type: "ANALYTICS_TRACK",
        event: "posting_notification_shown",
        properties: {
          surface: "notification",
          posting_id: "0123456789abcdef0123456789abcdef",
          ...input,
        },
      });
      expect(payloads).toEqual([
        expect.objectContaining({
          properties: {
            surface: "notification",
            posting_id: "0123456789abcdef0123456789abcdef",
            ...expected,
            $process_person_profile: false,
          },
        }),
      ]);
    },
  );
  it("records allowlisted events on the console without sending when no key is configured", async () => {
    const debug = vi.spyOn(console, "debug").mockImplementation(() => {});
    try {
      const { handle, payloads, values } = collector(" ");
      await handle({
        type: "ANALYTICS_TRACK",
        event: "posting_notification_shown",
        properties: {
          surface: "notification",
          posting_id: "0123456789abcdef0123456789abcdef",
          delay_ms: 250,
          company: "synthetic-company",
        },
      });
      expect(payloads).toEqual([]);
      expect(values).toEqual({});
      expect(debug).toHaveBeenCalledTimes(1);
      expect(debug.mock.calls[0]).toEqual([
        "[career-form analytics]",
        "posting_notification_shown",
        {
          surface: "notification",
          posting_id: "0123456789abcdef0123456789abcdef",
          delay_ms: 250,
        },
      ]);
      await handle({ type: "ANALYTICS_TRACK", event: "nope", properties: {} });
      expect(debug).toHaveBeenCalledTimes(1);
    } finally {
      debug.mockRestore();
    }
  });
});

describe("role count property", () => {
  it.each([
    [{ role_count: 0 }, { role_count: 0 }],
    [{ role_count: 3 }, { role_count: 3 }],
    [{ role_count: -1 }, {}],
    [{ role_count: 1.5 }, {}],
    [{ role_count: "3" }, {}],
    [{ roles: ["IT.BACKEND"] }, {}],
  ])(
    "keeps only a non-negative integer role_count and never codes: %j",
    async (input, expected) => {
      const { handle, payloads } = collector();
      await handle({
        type: "ANALYTICS_TRACK",
        event: "push_roles_saved",
        properties: { surface: "options", ...input },
      });
      expect(payloads).toEqual([
        expect.objectContaining({
          event: "push_roles_saved",
          properties: {
            surface: "options",
            ...expected,
            $process_person_profile: false,
          },
        }),
      ]);
    },
  );
});

describe("onboarding step property", () => {
  it.each([
    [{ step: "intro" }, { step: "intro" }],
    [{ step: "skipped" }, { step: "skipped" }],
    // A name from an earlier version is no longer sent.
    [{ step: "usage" }, {}],
    [{ step: "phone" }, {}],
    [{ step: 3 }, {}],
  ])("keeps only a known onboarding step name: %j", async (input, expected) => {
    const { handle, payloads } = collector();
    await handle({
      type: "ANALYTICS_TRACK",
      event: "onboarding_step_viewed",
      properties: { surface: "extension_onboarding", ...input },
    });
    expect(payloads).toEqual([
      expect.objectContaining({
        event: "onboarding_step_viewed",
        properties: {
          surface: "extension_onboarding",
          ...expected,
          $process_person_profile: false,
        },
      }),
    ]);
  });
});
