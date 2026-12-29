// @vitest-environment jsdom
import { expect, test, vi, afterEach } from "vitest";
import { render, fireEvent, screen, cleanup } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { TasteAnalysis } from "./Moriarty";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
function mount(personal: boolean) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  client.setQueryData(["moriarty"], {
    enabled: true,
    global: true,
    personal,
    taste: true,
  });
  const fetch = vi.fn(async () =>
    Response.json({
      score: 79,
      verdict: "A promising match.",
      confidence: "Some overlap",
      matches: ["Mystery"],
      cautions: [],
    }),
  );
  vi.stubGlobal("fetch", fetch);
  render(
    <QueryClientProvider client={client}>
      <TasteAnalysis id={17} />
    </QueryClientProvider>,
  );
  return fetch;
}
test("personal opt-out hides taste without requesting a score", () => {
  const fetch = mount(false);
  expect(screen.queryByRole("button")).toBeNull();
  expect(fetch).not.toHaveBeenCalled();
});
test("taste is requested once on demand and displays textual evidence", async () => {
  const fetch = mount(true);
  expect(fetch).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole("button"));
  await screen.findByText("79%");
  expect(screen.getByText(/Mystery/)).toBeTruthy();
  fireEvent.click(screen.getByRole("button"));
  expect(screen.queryByText(/Mystery/)).toBeNull();
  fireEvent.click(screen.getByRole("button"));
  expect(fetch).toHaveBeenCalledTimes(1);
});
