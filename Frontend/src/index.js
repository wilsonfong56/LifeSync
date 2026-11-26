import React from "react";
import ReactDOM from "react-dom/client";
import { BrowserRouter, Route, Routes } from "react-router-dom";
import { GoogleOAuthProvider } from "@react-oauth/google";
import "./index.css";
import App from "./App";
import CalendarPage from "./CalendarPage";
import { GOOGLE_CLIENT_ID } from "./lib/api";

const routes = (
  <BrowserRouter>
    <Routes>
      <Route path="/" element={<App />} />
      <Route path="/calendar" element={<CalendarPage />} />
    </Routes>
  </BrowserRouter>
);

ReactDOM.createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    {GOOGLE_CLIENT_ID ? <GoogleOAuthProvider clientId={GOOGLE_CLIENT_ID}>{routes}</GoogleOAuthProvider> : routes}
  </React.StrictMode>
);
