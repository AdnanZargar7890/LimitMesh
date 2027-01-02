import {
  LayoutDashboard,
  ChartNoAxesCombined,
  Layers,
  SlidersHorizontal,
  CalendarDays,
  Gauge,
  KeyRound,
  Waypoints,
} from "lucide-react";

export const groups = [
  {
    title: "Monitor",
    items: [
      { title: "Dashboard", url: "/", icon: LayoutDashboard },
      { title: "Analytics", url: "/analytics", icon: ChartNoAxesCombined },
    ],
  },
  {
    title: "Rate limiting",
    items: [
      { title: "Algorithms", url: "/algorithms", icon: Layers },
      { title: "Adaptive limits", url: "/adaptive", icon: Waypoints },
      { title: "Load testing", url: "/load-testing", icon: Gauge },
    ],
  },
  {
    title: "Manage",
    items: [
      { title: "API keys", url: "/api-keys", icon: KeyRound },
      { title: "Configuration", url: "/configuration", icon: SlidersHorizontal },
      { title: "Scheduling", url: "/scheduling", icon: CalendarDays },
    ],
  },
];
