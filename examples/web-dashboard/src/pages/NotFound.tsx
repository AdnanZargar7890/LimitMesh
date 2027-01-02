import { Link } from "@/lib/router";
import { Button } from "@/components/ui/button";

export default function NotFound() {
  return (
    <main className="grid min-h-dvh place-content-center gap-5 text-center">
      <img src="/brand/limitmesh-mark-light.svg" alt="LimitMesh" className="mx-auto w-14 dark:invert" />
      <h1 className="text-2xl font-semibold">Page not found</h1>
      <Button asChild>
        <Link to="/">Back to dashboard</Link>
      </Button>
    </main>
  );
}
