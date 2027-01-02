import { useState, type ReactNode } from "react";
import { ArrowRight, LockKeyhole } from "lucide-react";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { useApp } from "@/contexts/AppContext";
import { Link } from "@/lib/router";

export function AdminLogin() {
  const { signIn } = useApp();
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  return (
    <form
      className="space-y-5"
      onSubmit={async (event) => {
        event.preventDefault();
        const password = String(new FormData(event.currentTarget).get("password"));
        setBusy(true);
        setError("");
        try {
          await signIn(password);
        } catch {
          setError("Could not sign in. Check the password and API connection.");
        } finally {
          setBusy(false);
        }
      }}
    >
      <div className="flex size-11 items-center justify-center rounded-xl bg-accent text-primary">
        <LockKeyhole size={21} />
      </div>
      <div>
        <h2 className="text-xl font-semibold">Admin sign-in</h2>
        <p className="mt-1 text-sm text-muted-foreground">Access live traffic and manage your rate limits.</p>
      </div>
      <label className="block text-sm font-medium">
        Admin password
        <Input type="password" name="password" className="mt-2" required autoComplete="current-password" />
      </label>
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
      <Button className="w-full" disabled={busy}>
        {busy ? "Signing in…" : "Sign in"}
        <ArrowRight />
      </Button>
    </form>
  );
}

export function AdminSession({ children }: { children: ReactNode }) {
  const { signedIn } = useApp();
  return signedIn ? (
    <>{children}</>
  ) : (
    <div className="mx-auto mt-[8vh] max-w-sm space-y-5 rounded-2xl border bg-card p-7 shadow-sm">
      <AdminLogin />
      <Link to="/" className="block text-center text-sm font-medium text-primary">
        Back to demo dashboard
      </Link>
    </div>
  );
}
