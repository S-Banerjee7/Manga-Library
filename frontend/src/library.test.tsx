// @vitest-environment jsdom
import { test, expect, vi } from "vitest";
import { render, fireEvent, screen } from "@testing-library/react";
import { Stars } from "./library";
test("half stars and unrated stay distinct", () => {
  const change = vi.fn();
  render(<Stars value={4.5} rate={change} />);
  fireEvent.click(screen.getByLabelText("Rate 1.5"));
  fireEvent.click(screen.getByLabelText("Clear rating"));
  expect(change.mock.calls).toEqual([[1.5], [null]]);
});
