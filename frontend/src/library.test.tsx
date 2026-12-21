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

import { PasswordField } from "./PasswordField";
import { PublicationBadge } from "./releases";
import type { Entry } from "./api";

test("revealing a password leaves the form and value intact", () => {
  const submit = vi.fn();
  render(<form onSubmit={submit}><PasswordField label="Password" defaultValue="example" /></form>);
  const input = screen.getByLabelText("Password") as HTMLInputElement;
  expect(input.type).toBe("password");
  fireEvent.click(screen.getByRole("button", { name:"Show password" }));
  expect(input.type).toBe("text");
  fireEvent.click(screen.getByRole("button", { name:"Hide password" }));
  expect(input.type).toBe("password");
  expect(input.value).toBe("example");
  expect(submit).not.toHaveBeenCalled();
});
test("publication is separate from reading status", () => {
  const {rerender} = render(<PublicationBadge entry={{publication:"hiatus",status:"Reading"} as Entry} />);
  expect(screen.getByText("Publication · Hiatus")).toBeTruthy();
  rerender(<PublicationBadge entry={{publication:"releasing"} as Entry} />);
  expect(screen.getByText("Publication · Ongoing")).toBeTruthy();
});
