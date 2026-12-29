/** Moriarty's A5 emblem. Simplified strokes at toolbar size keep the monocle legible. */
export function Professor({ portrait = false }: { portrait?: boolean }) {
  return (
    <svg
      viewBox="0 0 112 116"
      width={portrait ? 84 : 22}
      height={portrait ? 87 : 23}
      aria-hidden="true"
      className={portrait ? "professor portrait" : "professor"}
      fill="none"
    >
      <path
        fill="#080e14"
        d="M1 18 16 9V0Q43 10 56 36 69 10 96 0V9L111 18V111L84 99 56 116 27 99 1 111Z"
      />
      <g fill="#e0e5eb">
        <path d="M16 1V10Q42 20 56 46 46 16 16 1M96 1V10Q70 20 56 46 66 16 96 1" />
        <path d="M7 11V19Q38 28 56 48 40 21 7 11M105 11V19Q74 28 56 48 72 21 105 11" />
        <path d="M2 20Q36 35 56 51 76 35 110 20V76Q105 53 94 43 74 43 56 72 44 54 20 43 8 54 2 76Z" />
        <path d="M4 110Q4 70 16 51L17 85Q8 95 4 110M108 110Q108 70 96 51L95 85Q104 95 108 110" />
        <path d="M52 78 56 73 60 78 56 88Z" />
        <path d="M28 99Q44 103 55 109L56 112 57 109Q68 103 84 99L65 115 58 109 56 115 54 109 46 115Z" />
      </g>
      {portrait && (
        <path
          fill="#c1cbd3"
          d="M19 62Q23 73 29 79 34 86 36 100 33 89 25 81 19 74 19 62M92 65Q90 74 83 80 79 86 76 100 80 89 87 81 93 73 92 65M23 53Q36 54 49 63 35 57 23 53"
        />
      )}
      <path
        fill="#1cdf88"
        d="M30 57 46 63Q36 70 30 57M68 62 84 56Q80 69 68 62"
      />
      {portrait && (
        <path
          fill="#080e14"
          d="M36 58Q38 65 42 60L40 57M73 59Q76 64 79 57L76 55"
        />
      )}
      <circle
        cx="78"
        cy="61"
        r="13"
        stroke="#f2f5fa"
        strokeWidth={portrait ? 1.5 : 3.7}
      />
      <path
        stroke="#d6e1e7"
        strokeWidth={portrait ? 1.3 : 2.8}
        d="M91 61H94V97"
      />
      <circle cx="94" cy="61" r="1.7" fill="#fff" />
    </svg>
  );
}
