export type Chapter = {
  readerUrl?: string | null;
  label: string;
  title: string;
  date: string;
};

function safe(row: Chapter) {
  if (!row.readerUrl) return row;
  try {
    const url = new URL(row.readerUrl);
    if (url.protocol === "https:" && !url.username && !url.password) return row;
  } catch {
    /* Keep the source row even if its link is malformed. */
  }
  return { ...row, readerUrl: null };
}

// Never coerce a part number or a suffix. Only padded whole chapters can be aliases.
function whole(label: string) {
  return /^\d+$/.test(label) ? label.replace(/^0+(?=\d)/, "") : undefined;
}

export function joinChapters(primary: Chapter[], supplemental: Chapter[]) {
  const direct = new Map<string, Chapter>();
  const conflicts = new Set<string>();
  const numbers = new Map<string, Chapter | null>();
  for (const row of supplemental.map(safe)) {
    if (!row.readerUrl) continue;
    if (direct.has(row.label)) {
      if (direct.get(row.label)?.readerUrl !== row.readerUrl)
        conflicts.add(row.label);
      continue;
    }
    direct.set(row.label, row);
    const key = whole(row.label);
    if (key) numbers.set(key, numbers.has(key) ? null : row);
  }
  for (const label of conflicts) {
    direct.delete(label);
    const key = whole(label);
    if (key) numbers.set(key, null);
  }
  if (!primary.length) return Array.from(direct.values());
  const seen = new Set<string>(),
    ambiguous = new Set<string>();
  for (const row of primary) {
    const key = whole(row.label);
    if (!key) continue;
    if (seen.has(key)) ambiguous.add(key);
    seen.add(key);
  }
  return primary.map(safe).map((row) => {
    if (row.readerUrl) return row;
    const key = whole(row.label);
    const match =
      direct.get(row.label) ??
      (key && !ambiguous.has(key) ? numbers.get(key) : null);
    return match ? { ...row, readerUrl: match.readerUrl } : row;
  });
}

// Compare unique chapter names, never apply a numeric shift based on a count alone.
export function coverage(primary: Chapter[], alternative: Chapter[]) {
  function anchors(rows: Chapter[]) {
    const out = new Map<string, number | null>();
    for (const r of rows) {
      const name = r.title?.trim().toLowerCase();
      if (
        !name ||
        name.length < 5 ||
        !/^\d{1,8}$/.test(r.label) ||
        /^chapter\s+\d/.test(name)
      )
        continue;
      const value = Number(r.label);
      out.set(name, out.has(name) && out.get(name) !== value ? null : value);
    }
    return out;
  }
  const left = anchors(primary),
    right = anchors(alternative);
  const votes = new Map<number, number>();
  for (const [title, value] of left) {
    const other = right.get(title);
    if (value != null && other != null)
      votes.set(other - value, (votes.get(other - value) || 0) + 1);
  }
  const offset =
    votes.size === 1 && [...votes.values()][0] >= 3
      ? [...votes.keys()][0]
      : undefined;
  const flags = new Set<string>();
  for (const r of [...primary, ...alternative]) {
    const label = r.label + " " + r.title;
    if (/prologue|prelude|^0\s/i.test(label)) flags.add("Prologue or zero");
    if (/\b(?:s|v|season|vol(?:ume)?)[. ]*\d/i.test(label))
      flags.add("Volume or season numbering");
    if (/\d\.\d/.test(r.label)) flags.add("Decimal labels");
    if (/special|extra|bonus|omake|\d[a-z]$/i.test(label.trim()))
      flags.add("Specials or parts");
  }
  if (votes.size > 1) flags.add("Inconsistent numbering");
  if (offset)
    flags.add(
      "Possible shift " +
        (offset > 0 ? "+" : "") +
        offset +
        " across matching names",
    );
  return [...flags];
}
