import { Menu, Moon, Sun, PanelLeft, ChevronRight, LogOut, LogIn } from "lucide-react";
import { useTheme } from "next-themes";
import { Button } from "@/components/ui/button";
import { useLocation } from "@/lib/router";
import { groups } from "./navigation";
import { useApp } from "@/contexts/AppContext";
import { AdminLogin } from "@/components/AdminSession";
import { Dialog, DialogContent, DialogTitle, DialogTrigger } from "@/components/ui/dialog";

export function TopNav({ onMenuClick }: { onMenuClick: () => void }) {
  const { resolvedTheme, setTheme } = useTheme();
  const { signedIn, signOut } = useApp();
  const { pathname } = useLocation();
  const page = groups.flatMap((group) => group.items).find((item) => item.url === pathname);
  const dark = resolvedTheme === "dark";
  return (
    <header className="topbar">
      <Button variant="ghost" size="icon" onClick={onMenuClick} aria-label="Toggle navigation">
        <Menu className="lg:hidden" />
        <PanelLeft className="hidden lg:block" />
      </Button>
      <span className="hidden border-l pl-5 text-muted-foreground sm:inline">Workspace</span>
      <ChevronRight size={14} className="hidden text-muted-foreground sm:block" />
      <span className="truncate font-medium">{page?.title}</span>
      <Button
        className="ml-auto"
        variant="ghost"
        size="icon"
        onClick={() => setTheme(dark ? "light" : "dark")}
        aria-label={dark ? "Use light theme" : "Use dark theme"}
      >
        {dark ? <Sun /> : <Moon />}
      </Button>
      {signedIn ? (
        <Button size="sm" variant="outline" onClick={signOut}>
          <LogOut /> Sign out
        </Button>
      ) : (
        <Dialog>
          <DialogTrigger asChild>
            <Button size="sm" variant="outline">
              <LogIn /> Sign in
            </Button>
          </DialogTrigger>
          <DialogContent className="max-w-sm" aria-describedby={undefined}>
            <DialogTitle className="sr-only">Admin access</DialogTitle>
            <AdminLogin />
          </DialogContent>
        </Dialog>
      )}
    </header>
  );
}
