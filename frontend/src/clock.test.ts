import {it,expect,afterEach} from "vitest";
import {applyZone,readerZone,instant,fallbackZone} from "./clock";
afterEach(()=>applyZone(fallbackZone));
it("keeps database instants stable across devices and DST",()=>{
  applyZone("America/New_York");
  const wall=new Intl.DateTimeFormat("en-GB",{timeZone:readerZone,hour:"2-digit",hourCycle:"h23"});
  expect(wall.format(instant("2026-03-08T06:59:59.999999"))).toBe("01");
  expect(wall.format(instant("2026-03-08T07:00:00Z"))).toBe("03");
  expect(+instant("2026-01-01 00:00:00")).toBe(+instant("2026-01-01T05:30:00+05:30"));
  applyZone("Invalid/Region");
  expect(readerZone).toBe("Asia/Kolkata");
});
