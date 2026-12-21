/** Grey shapes shown while something loads, so the page never looks empty or broken. */
export function Skeleton({ className = 'h-4 w-full' }) {
  return <span aria-hidden="true" className={`block animate-pulse rounded-xl bg-slate-200/80 ${className}`} />;
}

/** A page-like placeholder: a title, a row of tiles and a few cards. */
export default function PageSkeleton({ cards = 3, tiles = false }) {
  return (
    <div role="status" aria-busy="true" className="space-y-4 py-2">
      <span className="sr-only">Loading</span>
      {tiles && (
        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <Skeleton key={i} className="h-24" />
          ))}
        </div>
      )}
      {Array.from({ length: cards }, (_, i) => (
        <div key={i} className="card flex gap-4 p-5">
          <Skeleton className="h-16 w-16 shrink-0" />
          <div className="flex-1 space-y-3 py-1">
            <Skeleton className="h-5 w-1/2" />
            <Skeleton className="h-4 w-4/5" />
            <Skeleton className="h-4 w-1/3" />
          </div>
        </div>
      ))}
    </div>
  );
}
