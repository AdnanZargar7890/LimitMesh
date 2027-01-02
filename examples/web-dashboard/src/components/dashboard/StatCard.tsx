import { type LucideIcon } from "lucide-react";
import { Card } from "@/components/ui/card";

interface Props {
  label: string;
  value: string;
  icon: LucideIcon;
  color: string;
  values: number[];
}

export function StatCard({ label, value, icon: Icon, color, values }: Props) {
  const max = Math.max(1, ...values);
  const points = values
    .map((v, i) => [(i * 100) / (values.length - 1), 33 - (v / max) * 30].join(","))
    .join(" ");
  return (
    <Card className="metric">
      <div className="flex items-center gap-2 text-sm font-medium text-muted-foreground">
        <span style={{ color }}>
          <Icon size={16} />
        </span>
        {label}
      </div>
      <div className="mt-3 flex items-end justify-between gap-2">
        <strong>{value}</strong>
        {values.length > 1 && (
          <svg viewBox="0 0 100 36" aria-hidden="true" style={{ color }} className="min-w-0 max-w-[40%]">
            <polyline
              points={points}
              stroke="currentColor"
              strokeWidth="2.2"
              strokeLinejoin="round"
              strokeLinecap="round"
              fill="none"
            />
          </svg>
        )}
      </div>
    </Card>
  );
}
