export default function StatCard({ icon, label, value, badge }) {
  return (
    <div className="card flex items-center gap-3 p-4">
      <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-50 text-lg">{icon}</span>
      <div>
        <p className="text-[11px] font-medium text-slate-500">{label}</p>
        <p className="flex items-center gap-2 text-xl font-extrabold text-slate-900">
          {value}
          {badge ? <span className="badge bg-brand-700 text-white">{badge}</span> : null}
        </p>
      </div>
    </div>
  );
}
