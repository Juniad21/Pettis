import Logo from '@/components/Logo';

export default function AuthShell({ title, subtitle, children, footer }) {
  return (
    <main className="grid min-h-screen lg:grid-cols-2">
      <section className="hidden flex-col justify-between bg-gradient-to-br from-brand-700 to-brand-900 p-10 text-white lg:flex">
        <Logo light />
        <div>
          <h2 className="text-4xl font-extrabold leading-tight">
            Every pet deserves
            <br />a way home.
          </h2>
          <p className="mt-4 max-w-md text-brand-100">
            Create a Smart Pet ID, print the QR tag, and get an instant alert the moment someone scans it.
          </p>
          <div className="mt-8 text-6xl">🐶 🐱 🐰</div>
        </div>
        <p className="text-xs text-brand-200">CSE471 • Group 4 • Pettis</p>
      </section>

      <section className="flex items-center justify-center p-6">
        <div className="w-full max-w-sm">
          <div className="mb-6 lg:hidden">
            <Logo />
          </div>
          <h1 className="text-2xl font-extrabold text-slate-900">{title}</h1>
          <p className="mb-6 mt-1 text-sm text-slate-500">{subtitle}</p>
          {children}
          <div className="mt-5 text-center text-sm text-slate-600">{footer}</div>
        </div>
      </section>
    </main>
  );
}
