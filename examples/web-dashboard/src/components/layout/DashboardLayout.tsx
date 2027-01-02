import { useState, type ReactNode } from "react";
import { Sidebar } from "./Sidebar";
import { TopNav } from "./TopNav";
import { Sheet, SheetContent, SheetTitle } from "@/components/ui/sheet";
import { useLocation } from "@/lib/router";

export const DashboardLayout = ({ children }: { children: ReactNode }) => {
  const [compact, setCompact] = useState(false);
  const [drawer, setDrawer] = useState(false);
  const { pathname } = useLocation();
  return (
    <div className="flex h-dvh overflow-hidden">
      <aside className="hidden lg:block">
        <Sidebar compact={compact} />
      </aside>
      <Sheet open={drawer} onOpenChange={setDrawer}>
        <SheetContent side="left" className="mobile-menu w-64 p-0" aria-describedby={undefined}>
          <SheetTitle className="sr-only">LimitMesh navigation</SheetTitle>
          <Sidebar close={() => setDrawer(false)} />
        </SheetContent>
      </Sheet>
      <div className="flex min-w-0 flex-1 flex-col">
        <TopNav
          onMenuClick={() =>
            window.matchMedia("(min-width: 64rem)").matches ? setCompact((value) => !value) : setDrawer(true)
          }
        />
        <main key={pathname} className="min-h-0 flex-1 overflow-y-auto">
          <div className="workspace">{children}</div>
        </main>
      </div>
    </div>
  );
};
