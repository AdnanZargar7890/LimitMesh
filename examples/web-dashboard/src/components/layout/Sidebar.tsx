import { Github, ArrowUpRight } from "lucide-react";
import { Link, NavLink } from "@/lib/router";
import { groups } from "./navigation";

export function Sidebar({ compact = false, close }: { compact?: boolean; close?: () => void }) {
  const logo = compact ? "mark" : "lockup";
  return (
    <div className={compact ? "rail compact" : "rail"}>
      <Link className="brand" to="/" onClick={close}>
        <img className="dark:hidden" src={"/brand/limitmesh-" + logo + "-light.svg"} alt="LimitMesh" />
        <img className="hidden dark:block" src={"/brand/limitmesh-" + logo + "-dark.svg"} alt="LimitMesh" />
      </Link>
      <nav aria-label="Main navigation" className="flex-1">
        {groups.map((group) => (
          <section key={group.title}>
            <h2>{group.title}</h2>
            {group.items.map(({ url, title, icon: Icon }) => (
              <NavLink key={url} end to={url} title={title} onClick={close} aria-label={title}>
                <Icon size={18} />
                <span>{title}</span>
              </NavLink>
            ))}
          </section>
        ))}
      </nav>
      <a
        className="repo"
        href="https://github.com/AdnanZargar7890/LimitMesh"
        target="_blank"
        rel="noreferrer"
        aria-label="GitHub repository"
      >
        <Github size={18} />
        <span>View on GitHub</span>
        {!compact && <ArrowUpRight size={15} className="ml-auto" />}
      </a>
    </div>
  );
}
