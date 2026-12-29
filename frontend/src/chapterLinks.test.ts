import { expect, test } from "vitest";
import { joinChapters } from "./chapterLinks";
const ch = (label:string, readerUrl?:string) => ({label,readerUrl,title:"",date:""});
const url = "https://example.org/chapter/7";
test("link padding only when unambiguous and keep saved labels and destinations",()=>{
  expect(joinChapters([ch("007"),ch("8",url)],[ch("7",url),ch("8",url+"8")])).toEqual([ch("007",url),ch("8",url)]);
  expect(joinChapters([ch("007")],[ch("07",url),ch("7",url)])[0].readerUrl).toBeFalsy();
  expect(joinChapters([ch("007"),ch("7")],[ch("7",url)])[0].readerUrl).toBeFalsy();
  for(const label of ["7.1","7a","7.0"]) expect(joinChapters([ch(label)],[ch("7.10",url),ch("7",url)])[0].readerUrl).toBeFalsy();
});
test("unsafe URLs never become chapter links",()=>{
  for(const bad of ["not a URL","javascript:alert(1)","https://user:password@example.org/"]) {
    expect(joinChapters([], [ch("7",bad)])).toEqual([]);
    expect(joinChapters([ch("7",bad)],[ch("7",url)])[0].readerUrl).toBe(url);
  }
});
test("conflicting destinations cannot supply exact or padded links",()=>{
  const conflicts=[ch("7",url),ch("7",url+"b")];
  expect(joinChapters([ch("7"),ch("007")],conflicts).every(c=>!c.readerUrl)).toBe(true);
  expect(joinChapters([ch("7",url)],conflicts)[0].readerUrl).toBe(url);
  expect(joinChapters([ch("7")],[ch("7",url),ch("7",url)])[0].readerUrl).toBe(url);
});
