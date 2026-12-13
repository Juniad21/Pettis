import SosTabs from '@/components/sos/SosTabs';

/** Every SOS page gets the "My requests / Community board / My offers" tabs. */
export default function SosLayout({ children }) {
  return (
    <>
      <SosTabs />
      {children}
    </>
  );
}
