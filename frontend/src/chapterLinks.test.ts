import { expect, test } from "vitest";
import { joinChapters } from "./chapterLinks";
const ch = (label: string, readerUrl?: string) => ({
  label,
  readerUrl,
  title: "",
  date: "",
});
const url = "https://example.org/chapter/7";
test("link padding only when unambiguous and keep saved labels and destinations", () => {
  expect(
    joinChapters([ch("007"), ch("8", url)], [ch("7", url), ch("8", url + "8")]),
  ).toEqual([ch("007", url), ch("8", url)]);
  expect(
    joinChapters([ch("007")], [ch("07", url), ch("7", url)])[0].readerUrl,
  ).toBeFalsy();
  expect(
    joinChapters([ch("007"), ch("7")], [ch("7", url)])[0].readerUrl,
  ).toBeFalsy();
  for (const label of ["7.1", "7a", "7.0"])
    expect(
      joinChapters([ch(label)], [ch("7.10", url), ch("7", url)])[0].readerUrl,
    ).toBeFalsy();
});
test("unsafe URLs never become chapter links", () => {
  for (const bad of [
    "not a URL",
    "javascript:alert(1)",
    "https://user:password@example.org/",
  ]) {
    expect(joinChapters([], [ch("7", bad)])).toEqual([]);
    expect(joinChapters([ch("7", bad)], [ch("7", url)])[0].readerUrl).toBe(url);
  }
});
test("conflicting destinations cannot supply exact or padded links", () => {
  const conflicts = [ch("7", url), ch("7", url + "b")];
  expect(
    joinChapters([ch("7"), ch("007")], conflicts).every((c) => !c.readerUrl),
  ).toBe(true);
  expect(joinChapters([ch("7", url)], conflicts)[0].readerUrl).toBe(url);
  expect(
    joinChapters([ch("7")], [ch("7", url), ch("7", url)])[0].readerUrl,
  ).toBe(url);
});

import { coverage } from "./chapterLinks";
test("numbering patterns require independent anchors and never shift chapter destinations", () => {
  const left = ["Green leaves", "A winter storm", "The tower"].map(
    (title, i) => ({ ...ch(String(i + 1)), title }),
  );
  const right = left.map((row, i) => ({
    ...row,
    label: String(i + 2),
    readerUrl: url,
  }));
  expect(coverage(left, right).join()).toContain("+1");
  expect(coverage(left, right.slice(1)).join()).not.toContain("+1");
  expect(
    coverage(left, [...right.slice(0, 2), { ...right[2], label: "5" }]),
  ).toContain("Inconsistent numbering");
  expect(coverage([ch("Vol. 2"), ch("1.5"), ch("Prologue")], [])).toHaveLength(
    3,
  );
  expect(joinChapters(left, right)[0].readerUrl).toBeFalsy();
});

import {resolveCoverage} from "./chapterLinks";
test("29 labels with no English results stay visible without inventing range links",()=>{
  const primary=["0","0-1","0-6","86a",...Array.from({length:25},(_,i)=>String(i+1))].map(label=>ch(label));
  const before=resolveCoverage(primary,[],false);
  expect(before.rows).toEqual(primary);
  expect(before.linked).toBe(0);
  expect(before.flags).toContain("Ranges or split releases");
  const after=resolveCoverage(primary,[{series:"one",items:[ch("0",url),ch("6",url+"6"),ch("86",url+"86")]}],false);
  expect(after.linked).toBe(2);
  expect(after.rows.filter(r=>r.readerUrl).map(r=>r.label)).toEqual(["0","6"]);
});
test("conflicting page IDs and saved conflicts survive padding without losing direct links",()=>{
  const primary=[ch("007"),ch("8"),ch("9",url+"direct")];
  const pages=[{series:"one",items:[ch("7",url),ch("08",url+"8")]},
    {series:"one",items:[ch("7",url+"new"),ch("007",url+"007")],conflicts:["8"]}];
  const result=resolveCoverage(primary,pages,false);
  expect(result.disputed("007")).toBe(true);
  expect(result.blocked.size).toBe(2);
  expect(result.linked).toBe(1);
  expect(result.added).toBe(0);
  expect(result.rows[2].readerUrl).toBe(url+"direct");
});
