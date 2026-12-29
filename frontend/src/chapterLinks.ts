export type Chapter = { readerUrl?: string | null; label: string; title: string; date: string };

function safe(row: Chapter) {
  if (!row.readerUrl) return row;
  try {
    const url = new URL(row.readerUrl);
    if (url.protocol === "https:" && !url.username && !url.password) return row;
  } catch { /* Keep the source row even if its link is malformed. */ }
  return {...row, readerUrl: null};
}

// Never coerce a part number or a suffix. Only padded whole chapters can be aliases.
function whole(label: string) {
  return /^\d+$/.test(label) ? label.replace(/^0+(?=\d)/, "") : undefined;
}

export function joinChapters(primary: Chapter[], supplemental: Chapter[]) {
  const direct = new Map<string,Chapter>();
  const conflicts = new Set<string>();
  const numbers = new Map<string,Chapter | null>();
  for (const row of supplemental.map(safe)) {
    if (!row.readerUrl) continue;
    if (direct.has(row.label)) {
      if (direct.get(row.label)?.readerUrl!==row.readerUrl) conflicts.add(row.label);
      continue;
    }
    direct.set(row.label,row);
    const key = whole(row.label);
    if (key) numbers.set(key,numbers.has(key) ? null : row);
  }
  for (const label of conflicts) {
    direct.delete(label);
    const key=whole(label);
    if(key) numbers.set(key,null);
  }
  if (!primary.length) return Array.from(direct.values());
  const seen = new Set<string>(), ambiguous = new Set<string>();
  for (const row of primary) {
    const key = whole(row.label);
    if (!key) continue;
    if (seen.has(key)) ambiguous.add(key);
    seen.add(key);
  }
  return primary.map(safe).map(row => {
    if (row.readerUrl) return row;
    const key = whole(row.label);
    const match = direct.get(row.label) ?? (key && !ambiguous.has(key) ? numbers.get(key) : null);
    return match ? {...row,readerUrl:match.readerUrl} : row;
  });
}
