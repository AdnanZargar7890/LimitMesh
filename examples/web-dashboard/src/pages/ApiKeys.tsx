import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { toast } from "sonner";
import { AdminSession } from "@/components/AdminSession";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { rateLimiterApi } from "@/services/rateLimiterApi";

interface Credential {
  id: string;
  name: string;
  tenant: string;
  tier: string;
  capacity: number;
  refillRate: number;
  active: boolean;
  expiresAt?: string;
}
interface AccessEvent { timestamp: string; trace: string; status: number; durationMs: number }

const base = "/admin/credentials";

function Keys() {
  const [selected, select] = useState("");
  const [secret, setSecret] = useState("");
  const [busy, setBusy] = useState(false);
  const keys = useQuery({
    queryKey: ["credentials"],
    queryFn: () => rateLimiterApi.adminRequest<Credential[]>(base),
    refetchInterval: 15000,
  });
  const events = useQuery({
    queryKey: ["events", selected],
    enabled: Boolean(selected),
    queryFn: () => rateLimiterApi.adminRequest<AccessEvent[]>(base + "/" + selected + "/events"),
    refetchInterval: 10000,
  });

  async function change(path: string, method: string, body?: object) {
    if (busy) return;
    setBusy(true);
    try {
      const result = await rateLimiterApi.adminRequest<{secret?: string} | undefined>(
        base + path, { method, body: JSON.stringify(body) });
      if (result?.secret) setSecret(result.secret);
      if (method === "DELETE") select("");
      await keys.refetch();
      toast.success("Saved");
    } catch {
      toast.error("Could not save. Check the tenant tier, expiry and admin session.");
    } finally {
      setBusy(false);
    }
  }

  return <div className="space-y-6">
    <div><h1 className="text-3xl font-bold">API keys</h1>
      <p className="text-muted-foreground">Issue credentials and set a request budget for each tenant.</p>
    </div>
    {secret && <Card className="space-y-3 p-5" role="status">
      <h2 className="font-semibold">Copy this key now. It appears only once.</h2>
      <code className="block break-all select-all">{secret}</code>
      <Button onClick={() => setSecret("")}>Done</Button>
    </Card>}
    <Card className="p-5">
      <h2 className="mb-4 font-semibold">New API key</h2>
      <form className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" onSubmit={event => {
        event.preventDefault();
        const values = Object.fromEntries(new FormData(event.currentTarget));
        change("", "POST", { ...values, capacity: Number(values.capacity), refillRate: Number(values.refillRate),
          expiresAt: values.expiresAt ? new Date(String(values.expiresAt)).toISOString() : null });
      }}>
        <label>Key name<Input name="name" maxLength={100} required /></label>
        <label>Tenant<Input name="tenant" pattern="[a-zA-Z0-9_\-]{1,64}" required /></label>
        <label>Shared tenant budget
          <select name="tier" className="block h-10 w-full rounded-md border bg-background px-3">
            <option value="STARTER">Starter · 20 burst / 5 per second</option>
            <option value="TEAM">Team · 200 burst / 50 per second</option>
            <option value="BUSINESS">Business · 2,000 burst / 500 per second</option>
          </select>
        </label>
        <label>Key capacity<Input type="number" min="1" name="capacity" defaultValue="10" required /></label>
        <label>Key refill per second<Input type="number" min="1" name="refillRate" defaultValue="2" required /></label>
        <label>Expiration (optional)<Input name="expiresAt" type="datetime-local" /></label>
        <Button className="sm:justify-self-start" disabled={busy || Boolean(secret)}>Create key</Button>
      </form>
    </Card>
    {keys.isError && <p role="alert">Could not load credentials. Check Redis and your admin session.</p>}
    {keys.isLoading && <p>Loading keys…</p>}
    {keys.data?.length === 0 && <p>No managed keys yet.</p>}
    {keys.data?.map(key => <Card key={key.id} className="space-y-3 p-5">
      <h2 className="font-semibold">{key.name} · {key.tenant} · {key.tier}</h2>
      <p>{key.expiresAt && Date.parse(key.expiresAt) <= Date.now() ? "Expired" : key.active ? "Active" : "Inactive"}
        {" · "}{key.capacity} tokens · {key.refillRate}/s {key.expiresAt && "· expires " + new Date(key.expiresAt).toLocaleString()}</p>
      <div className="flex flex-wrap gap-2">
        <Button variant="outline" onClick={() => select(selected === key.id ? "" : key.id)}>Recent requests</Button>
        <Button variant="outline" disabled={busy} onClick={() => change("/" + key.id + (key.active ? "/deactivate" : "/activate"), "POST")}>
          {key.active ? "Deactivate" : "Activate"}
        </Button>
        <Button variant="outline" disabled={busy || Boolean(secret)} onClick={() => {
          if (confirm("Invalidate the current secret and issue a replacement?")) change("/" + key.id + "/rotate", "POST");
        }}>Rotate</Button>
        <Button variant="destructive" disabled={busy} onClick={() => {
          if (confirm("Permanently revoke " + key.name + "?")) change("/" + key.id, "DELETE");
        }}>Delete</Button>
      </div>
      {selected === key.id && <div className="max-h-60 overflow-auto text-sm">
        {events.isError && <p>Could not load requests.</p>}
        {events.data?.length === 0 && <p>No recorded decisions.</p>}
        {events.data?.map((row, index) => <p key={index}>{new Date(row.timestamp).toLocaleString()} · HTTP {row.status} · {row.durationMs} ms · {row.trace}</p>)}
      </div>}
    </Card>)}
  </div>;
}

export default function ApiKeys() {
  return <AdminSession><Keys /></AdminSession>;
}
