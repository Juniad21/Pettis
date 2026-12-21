// One guide in the list.
// Feature: Education Hub.
'use client';

import Link from 'next/link';
import { categoryMeta } from '@/features/education/utils/educationFormat';
import BookmarkButton from '@/features/education/components/BookmarkButton';
import Emoji from '@/components/ui/Emoji';

/** One guide in the Education Hub list. */
export default function EducationResourceCard({ resource, busy, onToggleBookmark }) {
  const cat = categoryMeta(resource.category);

  return (
    <article className="flex flex-col rounded-xl border border-slate-100 bg-white p-4 transition hover:border-brand-200">
      <div className="flex items-start justify-between gap-2">
        <div className="flex min-w-0 flex-wrap items-center gap-1.5">
          <span className={`badge ${cat.className}`}>
            <span aria-hidden="true" className="mr-1">
              <Emoji name={cat.icon} decorative />
            </span>
            {cat.label}
          </span>
          <span className="badge bg-slate-100 text-slate-600">{resource.species === 'All' ? 'All pets' : resource.species}</span>
          {!resource.translated && <span className="badge bg-sun-50 text-sun-700">English</span>}
        </div>
        <BookmarkButton compact saved={resource.bookmarked} busy={busy} onToggle={() => onToggleBookmark(resource)} />
      </div>

      <Link href={`/education/${resource.id}`} className="group mt-2 flex-1" lang={resource.lang}>
        <h3 className="break-words text-base font-extrabold text-brand-900 group-hover:text-brand-700">{resource.title}</h3>
        <p className="mt-1 break-words text-sm text-slate-600">{resource.summary}</p>
        <span className="mt-3 inline-block text-sm font-semibold text-brand-700 group-hover:underline">Read guide →</span>
      </Link>
    </article>
  );
}
