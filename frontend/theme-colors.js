/**
 * Dark mode in one place.
 *
 * The pages keep using normal classes (bg-white, text-slate-600, border-brand-100). For the shades listed below,
 * Tailwind writes a CSS variable instead of a fixed colour, and the variable has two values: the normal one, and the
 * dark one from this table. So no page needs a "dark:" class. A shade that is not listed looks the same in both themes.
 *
 * The same shade can need a different dark value for each job: brand-700 text must become light, but a brand-700 button
 * with white words must stay green. That is why there are three tables.
 */
const DARK = {
  // Backgrounds
  surface: {
    canvas: '#0a0d0c',
    white: '#141917',
    slate: { 50: '#1a201d', 100: '#222a26', 200: '#2d3732', 300: '#46534d', 400: '#6b7a73' },
    stone: { 100: '#262422' },
    mint: { 50: '#121c17', 100: '#1a2c23', 200: '#234034' },
    brand: { 50: '#17271e', 100: '#1f3a2c', 200: '#2a4f3b' },
    accent: { 50: '#2e1c0e', 100: '#462a13' },
    danger: { 50: '#2e1515', 100: '#441d1d' },
    info: { 50: '#12213a', 100: '#1a3156' },
    sun: { 50: '#2b210c', 100: '#3d2f10', 200: '#57431a' },
    violet: { 50: '#211a38', 100: '#2f2553' },
    pink: { 50: '#331525' },
    rose: { 50: '#33151b', 100: '#4a1d27' },
    cyan: { 50: '#0f2830', 100: '#153a46' },
    orange: { 50: '#2e1a0d', 100: '#45270f' },
    teal: { 50: '#0f2926' },
    lime: { 50: '#1d270d' },
    fuchsia: { 50: '#2e1433' },
  },
  // Words
  ink: {
    slate: { 500: '#93a29a', 600: '#b4c1ba', 700: '#ccd6d1', 800: '#e2e9e5', 900: '#f4f7f5' },
    brand: { 600: '#7fd0a0', 700: '#8edcae', 800: '#a9e6c1', 900: '#d3f5e0' },
    accent: { 600: '#ffa76b', 700: '#ffb482' },
    danger: { 500: '#ff9f9f', 600: '#ff9f9f', 700: '#ffb0b0', 800: '#ffc4c4' },
    info: { 600: '#8db8ff', 700: '#a5c8ff' },
    sun: { 600: '#f5c469', 700: '#f8d28a' },
    violet: { 700: '#c9b8ff', 800: '#dacfff' },
    pink: { 700: '#ffa9d1' },
    rose: { 600: '#ff9eb0', 700: '#ffb0be', 800: '#ffc4ce' },
    cyan: { 700: '#8adcf0', 800: '#aee9f7' },
    orange: { 700: '#ffb27a', 800: '#ffc69c' },
    teal: { 700: '#83ded1' },
    lime: { 700: '#c0e07a' },
    fuchsia: { 700: '#f0a9fa' },
  },
  // Borders, rings and dividing lines
  line: {
    white: '#141917',
    black: '#ffffff',
    slate: { 50: '#1a201d', 100: '#28322d', 200: '#35413b', 300: '#4c5a53' },
    mint: { 300: '#2f5743' },
    brand: { 100: '#25392e', 200: '#355544', 300: '#447059', 400: '#5bb07f', 500: '#5bb07f', 600: '#6fc491', 700: '#7fd0a0' },
    danger: { 100: '#5a2626', 200: '#6d2e2e', 500: '#e86a6a', 600: '#e86a6a' },
    sun: { 200: '#5a4519', 300: '#77591c' },
    info: { 100: '#223f6b', 200: '#2c5188', 600: '#5b93e6' },
  },
};

/** '#1f6b45' -> '31 107 69', the form Tailwind needs for classes with opacity such as bg-white/90. */
function rgb(hex) {
  const long = hex.length === 4 ? hex.replace(/[0-9a-f]/gi, '$&$&') : hex;
  return [1, 3, 5].map((i) => parseInt(long.slice(i, i + 2), 16)).join(' ');
}

/** Builds what tailwind.config.js needs: the colours of each job, and the CSS variables of both themes. */
module.exports = function buildTheme(palette) {
  const light = {};
  const dark = {};
  const colours = {};

  const add = (name, normal, inDark) => {
    light[name] = rgb(normal);
    dark[name] = rgb(inDark);
    return `rgb(var(${name}) / <alpha-value>)`;
  };

  for (const [job, table] of Object.entries(DARK)) {
    colours[job] = {};
    for (const [colour, shades] of Object.entries(table)) {
      colours[job][colour] =
        typeof shades === 'string'
          ? add(`--${job}-${colour}`, palette[colour], shades)
          : Object.fromEntries(
              Object.entries(shades).map(([shade, inDark]) => [
                shade,
                add(`--${job}-${colour}-${shade}`, palette[colour][shade], inDark),
              ])
            );
    }
  }
  return { colours, light, dark };
};
