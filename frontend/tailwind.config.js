const defaultColors = require('tailwindcss/colors');
const plugin = require('tailwindcss/plugin');
const buildTheme = require('./theme-colors');

const TOKENS = {
  // Pettis design tokens. Use the names, not raw colours:
  //   brand  = deep green, the main colour        mint   = soft green surfaces
  //   accent = warm orange, the one main action   danger = emergency
  //   info   = blue, neutral facts                sun    = amber, warnings
  brand: {
    50: '#effaf3',
    100: '#dcf1e4',
    200: '#bde3cb',
    300: '#8fcca7',
    400: '#5bb07f',
    500: '#339260',
    600: '#237a4c',
    700: '#1f6b45',
    800: '#185537',
    900: '#12402a',
  },
  mint: { 50: '#f1faf4', 100: '#e0f4e7', 200: '#c8ebd5', 300: '#a5dcba' },
  accent: { 50: '#fff4ea', 100: '#ffe4cc', 200: '#ffc796', 500: '#f07d1a', 600: '#c2570c', 700: '#9c430a' },
  danger: { 50: '#fef2f2', 100: '#fde0e0', 200: '#f9c4c4', 300: '#f29a9a', 500: '#dc3d3d', 600: '#c81e1e', 700: '#a51616', 800: '#851313' },
  info: { 50: '#eef5ff', 100: '#d9e8ff', 200: '#b6d1fb', 500: '#3b7ddd', 600: '#1d5fc4', 700: '#184d9e' },
  canvas: '#f3f8f4',
  paper: '#ffffff', // stays white in dark mode, for QR codes
  sun: { 50: '#fff8e6', 100: '#feefc6', 200: '#fde3a0', 300: '#fbcf6a', 500: '#d98a0b', 600: '#9a5b00', 700: '#7c4a03' },
};

const FROM_TAILWIND = ['white', 'black', 'slate', 'stone', 'violet', 'pink', 'rose', 'cyan', 'orange', 'teal', 'lime', 'fuchsia'];
const { colours, light, dark } = buildTheme({
  ...Object.fromEntries(FROM_TAILWIND.map((name) => [name, defaultColors[name]])),
  ...TOKENS,
});

/** @type {import('tailwindcss').Config} */
module.exports = {
  darkMode: 'class',
  content: ['./src/**/*.{js,jsx}'],
  theme: {
    screens: { xs: '420px', sm: '640px', md: '768px', lg: '1024px', xl: '1280px', '2xl': '1536px' },
    extend: {
      colors: TOKENS,
      // These four jobs change in dark mode, see theme-colors.js
      backgroundColor: colours.surface,
      textColor: colours.ink,
      borderColor: colours.line,
      ringColor: colours.line,
      stroke: { slate: { 100: 'rgb(var(--line-slate-200))' } },
      gradientColorStops: { white: colours.surface.white },
      ringOffsetColor: { DEFAULT: 'rgb(var(--surface-canvas))' },
      boxShadow: {
        card: '0 1px 2px rgba(16,40,28,0.05), 0 6px 18px rgba(16,40,28,0.07)',
        lift: '0 4px 10px rgba(16,40,28,0.08), 0 16px 36px rgba(16,40,28,0.14)',
      },
      keyframes: {
        pop: { from: { opacity: 0, transform: 'translateY(-4px) scale(0.98)' }, to: { opacity: 1, transform: 'none' } },
        fade: { from: { opacity: 0 }, to: { opacity: 1 } },
        rise: { from: { opacity: 0, transform: 'translateY(10px)' }, to: { opacity: 1, transform: 'none' } },
        drift: { '0%, 100%': { transform: 'translateY(0) rotate(0deg)' }, '50%': { transform: 'translateY(-18px) rotate(4deg)' } },
        burst: { '0%': { opacity: 0, transform: 'scale(0.3)' }, '25%': { opacity: 1, transform: 'scale(1.25)' }, '70%': { opacity: 1, transform: 'scale(1)' }, '100%': { opacity: 0, transform: 'scale(1.1) translateY(-24px)' } },
        fill: { from: { transform: 'scaleX(0)' }, to: { transform: 'scaleX(1)' } },
        shimmer: { '100%': { transform: 'translateX(100%)' } },
      },
      animation: {
        fade: 'fade 160ms ease-out',
        pop: 'pop 140ms ease-out',
        rise: 'rise 260ms ease-out both',
        shimmer: 'shimmer 1.4s infinite',
        drift: 'drift 14s ease-in-out infinite',
        burst: 'burst 800ms ease-out both',
        moment: 'fill 5s linear both', // the bar of one story
      },
    },
  },
  plugins: [plugin(({ addBase }) => addBase({ ':root': light, '.dark': dark }))],
};
