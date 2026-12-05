'use client';

import Link from 'next/link';
import { categoryMeta } from '@/lib/educationFormat';
import BookmarkButton from '@/components/BookmarkButton';

/** One guide in the Education Hub list. */
export default function EducationResourceCard({ resource, busy, onToggleBookmark }) {
  const cat = categoryMeta(resource.category);

  return (
    <article className="flex flex-col rounded-xl border border-slate-100 bg-white p-4 transition hover:border-brand-200">
      <div className="flex items-start justify-between gap-2">
        <div className="flex min-w-0 flex-wrap items-center gap-1.5">
          <span className={`badge ${cat.className}`}>
            <span aria-hidden="true" className="mr-1">
              {cat.icon}
            </span>
            {cat.label}
          </span>
          <span className="badge bg-slate-100 text-slate-600">{resource.species === 'All' ? 'All pets' : resource.species}</span>
          {!resource.translated && <span className="badge bg-amber-50 text-amber-700">English</span>}
        </div>
        <BookmarkButton compact saved={resource.bookmarked} busy={busy} onToggle={() => onToggleBookmark(resource)} />
      </div>

      <Link href={`/education/${resource.id}`} className="group mt-2 flex-1" lang={resource.lang}>
        <h3 className="break-words text-base font-extrabold text-slate-900 group-hover:text-brand-700">{resource.title}</h3>
        <p className="mt-1 break-words text-sm text-slate-500">{resource.summary}</p>
        <span className="mt-3 inline-block text-xs font-semibold text-brand-700 group-hover:underline">Read guide →</span>
      </Link>
    </article>
  );
}
