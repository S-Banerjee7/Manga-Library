// @vitest-environment jsdom
import {useState} from "react";
import {fireEvent, render} from "@testing-library/react";
import {expect, test} from "vitest";
import {CodeBoxes} from "./CodeBoxes";

function Form({disabled=false}) {
  const [value,set]=useState("");
  return <CodeBoxes value={value} set={set} email="reader@example.org" disabled={disabled}/>;
}
test("code entry supports keyboard navigation, autofill and full paste from any box",()=>{
  const view=render(<Form/>);
  const cells=view.getAllByRole("textbox") as HTMLInputElement[];
  const value=()=>cells.map(cell=>cell.value).join("");
  expect(cells.length).toBe(8);
  expect(view.container.textContent).not.toContain("reader@");
  fireEvent.change(cells[0],{target:{value:"o"}});
  expect(value()).toBe("");
  fireEvent.change(cells[0],{target:{value:"a"}});
  expect(document.activeElement).toBe(cells[1]);
  fireEvent.keyDown(cells[1],{key:"Backspace"});
  expect(document.activeElement).toBe(cells[0]);
  expect(value()).toBe("");
  fireEvent.paste(cells[4],{clipboardData:{getData:()=>"abcd-2345"}});
  expect(value()).toBe("ABCD2345");
  fireEvent.change(cells[0],{target:{value:"xyzw6789"}});
  expect(value()).toBe("XYZW6789");
  view.rerender(<Form disabled/>);
  expect(cells.every(c=>c.disabled)).toBe(true);
  view.unmount();
});
