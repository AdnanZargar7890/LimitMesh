import { useState, type ReactNode } from "react";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { rateLimiterApi } from "@/services/rateLimiterApi";

export function AdminSession({ children }: { children: ReactNode }) {
  const [ready, setReady] = useState(rateLimiterApi.signedIn);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  if (ready) {
    return <>
      <div className="flex justify-end">
        <Button variant="ghost" onClick={() => {
          rateLimiterApi.signOut();
          setReady(false);
        }}>Sign out of admin</Button>
      </div>
      {children}
    </>;
  }
  return <form className="mx-auto mt-12 max-w-md space-y-4 rounded-xl border bg-card p-6"
    onSubmit={async event => {
      event.preventDefault();
      const password = String(new FormData(event.currentTarget).get("password"));
      setBusy(true);
      try {
        await rateLimiterApi.signIn(password);
        setReady(true);
        setError("");
      } catch {
        setError("Could not sign in. Check the admin password and API connection.");
      } finally {
        setBusy(false);
      }
    }}>
    <h1 className="text-xl font-semibold">LimitMesh administration</h1>
    <Input type="password" name="password" placeholder="Admin password" aria-label="Admin password" required autoComplete="current-password" />
    {error && <p role="alert">{error}</p>}
    <Button disabled={busy}>Sign in</Button>
  </form>;
}
