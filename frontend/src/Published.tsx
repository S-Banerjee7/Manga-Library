type Values = Record<string, string>;
export const publishedOrder = "Published chapters";

export function Published({values, change}: {
  values?: Values;
  change?: (key: string, value: string) => void;
}) {
  const min = values?.minPublished, max = values?.maxPublished;
  const invalid = min && max && Number(min) > Number(max);
  return (
    <fieldset className="publishedRange">
      <legend>Published chapters</legend>
      <div>
        {(["min", "max"] as const).map(side => {
          const key = side + "Published";
          return <input key={key} name={key} type="number" min="0" step="any"
            inputMode="decimal" placeholder={side === "min" ? "Min" : "Max"}
            aria-label={(side === "min" ? "Minimum" : "Maximum") + " published chapters"}
            value={values ? values[key] || "" : undefined}
            onChange={e => change?.(key, e.target.value)} />;
        })}
      </div>
      <small>{invalid ? "The minimum can’t be higher than the maximum." : "We use the higher number of chapters reported for each title."}</small>
    </fieldset>
  );
}
