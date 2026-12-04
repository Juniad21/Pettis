import './globals.css';
import { AuthProvider } from '@/lib/AuthContext';

export const metadata = {
  title: 'Pettis - All-in-One Pet Care Platform',
  description: 'Smart Pet ID, vaccinations, health records, learning hub and an AI pet assistant.',
};

export default function RootLayout({ children }) {
  return (
    <html lang="en">
      <body>
        <AuthProvider>{children}</AuthProvider>
      </body>
    </html>
  );
}
