// Languages, topics and labels for guides.
// Feature: Education Hub.
// Education Hub (Stage 4) display helpers.

export const LANGUAGES = [
  { code: 'en', label: 'English' },
  { code: 'bn', label: 'বাংলা' },
  { code: 'hi', label: 'हिन्दी' },
];

export const CATEGORIES = [
  { value: 'FEEDING', label: 'Feeding', icon: 'stew', className: 'bg-sun-50 text-sun-700' },
  { value: 'TRAINING', label: 'Training', icon: 'ball', className: 'bg-info-50 text-info-700' },
  { value: 'GROOMING', label: 'Grooming', icon: 'bath', className: 'bg-violet-50 text-violet-700' },
  { value: 'HEALTH', label: 'Health', icon: 'stethoscope', className: 'bg-mint-100 text-brand-700' },
  { value: 'SAFETY', label: 'Safety', icon: 'shield', className: 'bg-orange-50 text-orange-700' },
  { value: 'BEHAVIOUR', label: 'Behaviour', icon: 'paw', className: 'bg-teal-50 text-teal-700' },
  { value: 'FIRST_AID', label: 'First aid', icon: 'helmet', className: 'bg-danger-50 text-danger-700' },
];

export const SPECIES = ['All', 'Dog', 'Cat', 'Rabbit', 'Bird'];

export function categoryMeta(value) {
  return CATEGORIES.find((c) => c.value === value) || { value, label: value, icon: 'book', className: 'bg-slate-100 text-slate-600' };
}

/** Badge for where the guide text came from (ResourceDetail.source). */
export const SOURCE_BADGES = {
  ORIGINAL: { label: 'Original', className: 'bg-slate-100 text-slate-600' },
  MANUAL: { label: 'Manual translation', className: 'bg-mint-100 text-brand-700' },
  API: { label: 'Translated by Google', className: 'bg-info-50 text-info-700' },
  FALLBACK: { label: 'Original', className: 'bg-slate-100 text-slate-600' },
};

const LANG_KEY = 'pettis_education_lang';

/** The remembered language, or 'en'. Storage can be blocked (private mode), so never throw. */
export function readSavedLang() {
  try {
    const saved = window.localStorage.getItem(LANG_KEY);
    return LANGUAGES.some((l) => l.code === saved) ? saved : 'en';
  } catch {
    return 'en';
  }
}

export function saveLang(code) {
  try {
    window.localStorage.setItem(LANG_KEY, code);
  } catch {
    // not remembered this time; the switch still works
  }
}

export function youtubeSearchUrl(query) {
  return `https://www.youtube.com/results?search_query=${encodeURIComponent(query || 'pet care')}`;
}

/**
 * System fonts that cover Bangla and Devanagari on Windows (Nirmala UI, Vrinda, Mangal), macOS/iOS
 * (Kohinoor, Sangam), Android/Linux (Noto). Latin text keeps the app's usual system font.
 */
export const EDUCATION_FONT_STACK = [
  'ui-sans-serif',
  'system-ui',
  '-apple-system',
  '"Segoe UI"',
  'Roboto',
  '"Helvetica Neue"',
  'Arial',
  '"Noto Sans Bengali"',
  '"Noto Sans Devanagari"',
  '"Nirmala UI"',
  'Vrinda',
  '"Shonar Bangla"',
  'Mangal',
  '"Kohinoor Bangla"',
  '"Kohinoor Devanagari"',
  '"Bangla Sangam MN"',
  '"Devanagari Sangam MN"',
  '"Hind Siliguri"',
  'sans-serif',
  '"Apple Color Emoji"',
  '"Segoe UI Emoji"',
].join(', ');
