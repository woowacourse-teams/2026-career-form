// USD rates per one million tokens. A rate saved in the browser overrides the default below.

// 공급자 공개 단가(2026-12-10 확인). 단가가 바뀌면 여기를 고친다. 출력 토큰을 과금하지 않는 모델은 0이다.
export const DEFAULT_PRICES = Object.freeze({
  'jev/jev-latest': { input: 0.042, output: 0 },
  'perplexity/pplx-decider-v1.3': { input: 0.02, output: 0 },
  'perplexity/pplx-decider-flash-v1.3': { input: 0.01, output: 0 },
  'openai-decisions/gpt-6-luna': { input: 0.1, output: 0 },
  'openai/gpt-6-luna': { input: 0.1, output: 0.5 },
});

/** 기본 단가에 브라우저에 저장한 단가를 덮는다. 저장한 값이 온전하지 않은 모델은 기본 단가를 쓴다. */
export function mergePrices(saved) {
  const merged = { ...DEFAULT_PRICES };
  for (const [model, rates] of Object.entries(saved ?? {})) {
    if (rates && rates.input != null && rates.output != null) merged[model] = rates;
  }
  return merged;
}

export function validRate(value) {
  if (value == null || String(value).trim() === '') return null;
  const rate = Number(value);
  if (!Number.isFinite(rate) || rate < 0 || rate > 1000000) {
    throw new RangeError('단가는 0 이상 1,000,000 이하의 숫자만 허용합니다.');
  }
  return rate;
}

export function estimateCost(inputTokens, outputTokens, rates) {
  if (!rates || rates.input == null || rates.output == null) return null;
  if (![inputTokens, outputTokens].every(value => Number.isFinite(value) && value >= 0)) return null;
  const input = validRate(rates.input);
  const output = validRate(rates.output);
  return (inputTokens * input + outputTokens * output) / 1000000;
}

export function formatUsd(value) {
  if (value == null) return '단가 미설정';
  if (value > 0 && value < 0.000001) return '< $0.000001';
  return new Intl.NumberFormat('en-US', {
    style: 'currency', currency: 'USD', minimumFractionDigits: 2, maximumFractionDigits: 6,
  }).format(value);
}
