/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ['./src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        // Pettis green palette (from the Figma designs)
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
        canvas: '#f4f7f4',
        sun: { 50: '#fff8e6', 200: '#fde3a0', 600: '#c2770a' },
      },
      boxShadow: {
        card: '0 1px 2px rgba(16,40,28,0.05), 0 4px 14px rgba(16,40,28,0.06)',
      },
    },
  },
  plugins: [],
};
