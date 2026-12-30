import { test, expect } from "vitest";
import { reviewEvidence } from "./reviewEvidence";
test("batch confidence respects edition, duplicate and chapter conflicts", () => {
  const item = {
    chapter: "01",
    token: "fixture",
    edition: "manga",
    suggestions: [{ exact: true, format: "manga", total: 10 }],
  };
  expect(reviewEvidence(item, false).group).toBe("Strong");
  expect(reviewEvidence(item, true).group).toBe("Conflict");
  expect(reviewEvidence({ ...item, edition: "novel" }, false).group).toBe(
    "Conflict",
  );
  expect(reviewEvidence({ ...item, chapter: "11" }, false).group).toBe(
    "Conflict",
  );
  for (const chapter of [
    "Vol.2 Ch.1",
    "S2",
    "Prologue",
    "00",
    "7a",
    "7.15",
    "6–7",
  ])
    expect(reviewEvidence({ ...item, chapter }, false).group).toBe("Numbering");
});
