import './globals.css';
import { AuthProvider } from '@/lib/AuthContext';
import ToastHost from '@/components/ui/Toast';
import { ConfirmHost } from '@/components/ui/Modal';

export const metadata = {
  title: 'Pettis - All-in-One Pet Care Platform',
  description: 'Smart Pet ID, vaccinations, health records, learning hub and an AI pet assistant.',
};

// Runs before the first paint, so a dark page never flashes white. Without a saved choice it follows the device.
const THEME_SCRIPT = `try{var t=localStorage.getItem('pettis_theme');document.documentElement.classList.toggle('dark',t?t==='dark':matchMedia('(prefers-color-scheme: dark)').matches)}catch(e){}`;

export default function RootLayout({ children }) {
  return (
    <html lang="en" suppressHydrationWarning>
      <body>
        <script dangerouslySetInnerHTML={{ __html: THEME_SCRIPT }} />
        <AuthProvider>{children}</AuthProvider>
        <ToastHost />
        <ConfirmHost />
      </body>
    </html>
  );
}
