import { Card } from "@/components/ui/card";
import { Database, BarChart3, Clock, Droplet, Info } from "lucide-react";
import { AlgorithmType } from "@/types/algorithms";
import { cn } from "@/lib/utils";
import { useState } from "react";
import { AlgorithmInfoModal } from "@/components/AlgorithmInfoModal";

interface AlgorithmSelectorProps {
  selected: AlgorithmType[];
  onToggle: (algorithm: AlgorithmType) => void;
}

const algorithms = [
  {
    type: "token-bucket" as AlgorithmType,
    name: "Token Bucket",
    icon: Database,
    description: "Allows bursts while maintaining average rate",
    color: "text-blue-600",
  },
  {
    type: "sliding-window" as AlgorithmType,
    name: "Sliding Window",
    icon: BarChart3,
    description: "Smooth rate limiting with rolling window",
    color: "text-purple-600",
  },
  {
    type: "fixed-window" as AlgorithmType,
    name: "Fixed Window",
    icon: Clock,
    description: "Simple counter reset at fixed intervals",
    color: "text-green-600",
  },
  {
    type: "leaky-bucket" as AlgorithmType,
    name: "Leaky Bucket",
    icon: Droplet,
    description: "Smooths traffic at constant output rate",
    color: "text-orange-600",
  },
];

export const AlgorithmSelector = ({ selected, onToggle }: AlgorithmSelectorProps) => {
  const [infoModalOpen, setInfoModalOpen] = useState(false);
  const [selectedAlgorithm, setSelectedAlgorithm] = useState<string | null>(null);

  return (
    <>
      <Card className="p-6">
        <h3 className="mb-4 text-lg font-semibold">Select algorithms</h3>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {algorithms.map(({ type, icon: Icon, name, description, color }) => {
            const active = selected.includes(type);
            return (
              <div key={type} className="relative">
                <button
                  type="button"
                  aria-pressed={active}
                  onClick={() => onToggle(type)}
                  className={cn(
                    "flex h-full w-full flex-col gap-3 rounded-xl border p-4 text-left transition-colors",
                    active ? "border-primary bg-accent" : "hover:border-primary/50",
                  )}
                >
                  <Icon size={20} className={active ? "text-primary" : color} />
                  <span className="text-sm font-semibold">{name}</span>
                  <span className="text-xs leading-relaxed text-muted-foreground">{description}</span>
                </button>
                <button
                  type="button"
                  className="absolute top-2 right-2 rounded-md p-2 text-muted-foreground hover:text-primary"
                  aria-label={"Learn more about " + name}
                  onClick={() => {
                    setSelectedAlgorithm(type);
                    setInfoModalOpen(true);
                  }}
                >
                  <Info size={16} />
                </button>
              </div>
            );
          })}
        </div>
      </Card>
      <AlgorithmInfoModal
        algorithm={selectedAlgorithm}
        open={infoModalOpen}
        onOpenChange={setInfoModalOpen}
      />
    </>
  );
};
