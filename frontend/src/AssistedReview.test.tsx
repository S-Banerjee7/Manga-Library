// @vitest-environment jsdom
import { test, expect, vi, afterEach } from "vitest";
import { render, fireEvent, screen, cleanup } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import AssistedReview from "./AssistedReview";
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
test("review excludes duplicate and uncertain targets and requires explicit confirmation", async () => {
  const queue = [1, 2, 3, 4].map((id) => ({
    id,
    revision: 0,
    title: "Rose garden " + id,
    chapter: "003.20",
  }));
  const changes: string[] = [];
  vi.stubGlobal("fetch", async (url: string, config: RequestInit) => {
    const data = JSON.parse(String(config.body ?? "{}"));
    if (url.endsWith("queue")) return Response.json(queue);
    if (url.endsWith("preview"))
      return Response.json({
        token: data.id === 3 ? null : "t" + data.id,
        reason: data.id === 3 ? "Similar wording only" : null,
        suggestions: [
          {
            id: data.id < 3 ? 1 : data.id,
            title: "Winter " + data.id,
            evidence: "Rose garden " + data.id,
            exact: data.id !== 3,
            format: "manga",
          },
        ],
      });
    changes.push(JSON.stringify(data));
    return Response.json({ receipt: "r" });
  });
  render(
    <MemoryRouter>
      <AssistedReview />
    </MemoryRouter>,
  );
  fireEvent.click(screen.getByText("Review in batches"));
  fireEvent.click(await screen.findByText("Check 4 titles"));
  const all = await screen.findByLabelText("Select all eligible matches");
  expect(screen.getAllByText("Same result for two entries")).toHaveLength(2);
  expect(screen.getAllByRole("checkbox")).toHaveLength(2);
  expect((all as HTMLInputElement).checked).toBe(false);
  fireEvent.click(all);
  fireEvent.click(screen.getByText("Review selection (1)"));
  expect(changes).toEqual([]);
  fireEvent.click(screen.getByText("Confirm links"));
  fireEvent.click(await screen.findByText("Undo batch"));
  await screen.findByText("Matches undone. Your list has been refreshed.");
  expect(changes).toEqual(['{"tokens":["t4"]}', '{"receipt":"r"}']);
});
