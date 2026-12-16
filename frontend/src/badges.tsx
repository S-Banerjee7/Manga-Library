import { ShieldCheck, Award } from "lucide-react";
export function Badges({ role, badges }: { role?: string; badges?: string }) {
  if (role === "ADMIN")
    return (
      <span className="rank staff">
        <ShieldCheck size={14} />
        Admin
      </span>
    );
  return (
    <>
      {badges
        ?.split(",")
        .filter(Boolean)
        .map((name, i) => (
          <span
            key={name + i}
            title="Decorative reader badge"
            className={"rank rank" + i}
          >
            <Award size={14} />
            {name}
          </span>
        ))}
    </>
  );
}
