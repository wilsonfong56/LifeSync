/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ["./src/**/*.{js,jsx,ts,tsx}"],
  theme: {
    extend: {
      fontFamily: {
        sans: ["Manrope", "system-ui", "-apple-system", "Segoe UI", "sans-serif"],
      },
      colors: {
        ink: "#1F2A24", // text, command bar
        muted: "#56645B", // secondary text (5.5:1 on paper)
        paper: "#EDF1EB", // page ground
        line: "#D5DDD1", // borders
        hairline: "#EEF2EC", // hour lines
        fixed: "#2F4538", // events with a fixed time
        flex: "#3E7B5A", // outline of events that can move
        field: "#2F3D35", // input inside the command bar
        proposed: { DEFAULT: "#FFF1DC", edge: "#A15C00", text: "#5C3400" },
        apply: "#F2C46D",
      },
    },
  },
  plugins: [],
};
