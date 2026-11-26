import React from "react";
import { Link } from "react-router-dom";
import { Calendar, Github } from "lucide-react";
import { GITHUB_URL } from "../../lib/api";

function Header({ children }) {
  return (
    <header className="sticky top-0 w-full bg-white/80 backdrop-blur-md border-b border-gray-100 z-50">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 flex justify-between items-center py-3 gap-3">
        <Link to="/" className="flex items-center space-x-2 shrink-0">
          <Calendar className="h-7 w-7 text-indigo-600" />
          <span className="text-xl sm:text-2xl font-bold bg-gradient-to-r from-indigo-600 to-purple-600 bg-clip-text text-transparent">
            LifeSync
          </span>
        </Link>
        <nav className="flex items-center gap-3 sm:gap-5">
          <a
            href={GITHUB_URL}
            target="_blank"
            rel="noreferrer"
            className="flex items-center gap-1.5 text-gray-600 hover:text-indigo-600 transition-colors text-sm"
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
