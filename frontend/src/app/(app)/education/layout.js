import { EDUCATION_FONT_STACK } from '@/features/education/utils/educationFormat';

/**
 * Education Hub pages only: a font stack that includes system Bangla and Devanagari fonts, and a little more
 * line height so stacked Indic vowel signs are not clipped. The root layout is left unchanged.
 */
export default function EducationLayout({ children }) {
  return <div style={{ fontFamily: EDUCATION_FONT_STACK, lineHeight: 1.6 }}>{children}</div>;
}
