type ReviewEvidence = {
  chapter: string;
  edition?: string;
  token?: string;
  reason?: string;
  suggestions: { exact: boolean; format: string; total?: number }[];
};

export function reviewEvidence(row: ReviewEvidence, duplicate: boolean) {
  const top = row.suggestions[0];
  if (duplicate)
    return {
      group: "Conflict",
      reason:
        "Two entries point to the same record. Compare both editions before linking.",
    };
  if (!top)
    return {
      group: "Unresolved",
      reason: "No candidate to verify. Check the source or another title.",
    };
  if (row.edition && row.edition !== top.format)
    return {
      group: "Conflict",
      reason: "The formats disagree. Check for an adaptation.",
    };
  if (
    /^\d{1,12}$/.test(row.chapter) &&
    top.total != null &&
    Number(row.chapter) > top.total
  )
    return {
      group: "Conflict",
      reason:
        "Progress exceeds the listed total. Check the source index for gaps or a numbering reset.",
    };
  if (/^(0+|prologue)$/i.test(row.chapter))
    return {
      group: "Numbering",
      reason: "Check whether the prologue is numbered separately.",
    };
  if (/(?:vol(?:ume)?|season|[sv])[. ]*\d/i.test(row.chapter))
    return {
      group: "Numbering",
      reason: "Compare volume or season boundaries before linking.",
    };
  if (row.chapter && !/^\d+$/.test(row.chapter))
    return {
      group: "Numbering",
      reason:
        "Keep the full part, range or special label. Check it in both lists.",
    };
  if (!row.token || !top.exact || row.suggestions.length > 1)
    return {
      group: "Compare",
      reason:
        "Check the author, publication year and language before choosing an edition.",
    };
  return {
    group: "Strong",
    reason:
      "One exact title or alias and no detected numbering conflict. Verify the source.",
  };
}
