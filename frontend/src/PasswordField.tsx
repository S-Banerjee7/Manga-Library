import { useId, useState, type ComponentProps } from "react";
import { Eye, EyeOff } from "lucide-react";

export function PasswordField({ label, ...props }: ComponentProps<"input"> & { label: string }) {
  const id = useId();
  const [visible, show] = useState(false);
  const Icon = visible ? EyeOff : Eye;
  const action = visible ? "Hide" : "Show";
  return (
    <div className="secretField">
      <label htmlFor={id}>{label}</label>
      <div>
        <input {...props} id={id} type={visible ? "text" : "password"} />
        <button type="button" aria-label={action + " " + label.toLowerCase()}
          aria-controls={id} disabled={props.disabled}
          onClick={() => show(!visible)}>
          <Icon size={18} aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
