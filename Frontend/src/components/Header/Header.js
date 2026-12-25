import React from "react";
import { Link } from "react-router-dom";
import { Calendar, Github } from "lucide-react";
import { GITHUB_URL } from "../../lib/api";

function Header({ children }) {
  return (
    <header className="sticky top-0 w-full bg-paper border-b border-line z-50">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 flex justify-between items-center py-3 gap-3">
        <Link to="/" className="flex items-center space-x-2 shrink-0">
          <Calendar className="h-6 w-6 text-flex" />
          <span className="text-xl sm:text-2xl font-extrabold tracking-tight text-ink">
            LifeSync
          </span>
        </Link>
        <nav className="flex items-center gap-3 sm:gap-5">
          <a
            href={GITHUB_URL}
            target="_blank"
            rel="noreferrer"
            className="flex items-center gap-1.5 text-muted hover:text-ink transition-colors text-sm"
          >
            <Github className="h-4 w-4" />
            <span className="hidden sm:inline">Source</span>
          </a>
          {children}
        </nav>
      </div>
    </header>
  );
}

export default Header;
