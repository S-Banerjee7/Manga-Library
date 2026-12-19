export const passwordHint = "Use 8 or more characters with an uppercase letter, a number and a symbol. A longer password is safer.";
export function passwordIssue(value:string){
  const length=Array.from(value.trim()).length;
  if(length<8)return "Password needs "+(8-length)+" more characters.";
  if(new TextEncoder().encode(value).length>72)return "Too long. Shorten your password or use fewer emojis.";
  return /\p{Lu}/u.test(value)&&/\p{Nd}/u.test(value)&&/[\p{P}\p{S}]/u.test(value)?"":passwordHint;
}
