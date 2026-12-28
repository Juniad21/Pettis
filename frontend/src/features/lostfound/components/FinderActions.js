// Call, text and share-location buttons for a finder.
// Feature: Lost and Found.
// Shown on PublicPetPage.js. What the buttons do is in useFinder.js.
import Emoji from '@/components/ui/Emoji';
import { finderMessage, smsLink, telLink, whatsAppLink } from '@/features/lostfound/utils/lostFoundLinks';

const BIG =
  'flex min-h-[60px] w-full items-center justify-center gap-3 rounded-2xl px-4 text-lg font-extrabold text-white shadow-card transition duration-150 hover:-translate-y-0.5 hover:shadow-lift active:scale-[0.98] disabled:pointer-events-none disabled:opacity-70';

function IconBox({ name }) {
  return (
    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-white">
      <Emoji name={name} size={22} decorative />
    </span>
  );
}

/** The four big buttons for a person who found the pet. One column on phones, two by two on wider screens. */
export default function FinderActions({ petName, ownerPhone, finder, preview }) {
  const text = finderMessage(petName, finder.coords);
  const tel = telLink(ownerPhone);
  const sms = smsLink(ownerPhone, text);
  const whatsApp = whatsAppLink(ownerPhone, text);
  const { location } = finder;

  return (
    <section aria-label={`Help ${petName}`} className="space-y-3">
      <h2 className="section-title">Is {petName} with you? Let the owner know</h2>
      <div className="grid gap-3 sm:grid-cols-2">
        {tel && (
          <a href={tel} className={`${BIG} bg-brand-700 hover:bg-brand-800`}>
            <IconBox name="phone" />
            Call owner
          </a>
        )}
        {sms && (
          <a href={sms} className={`${BIG} bg-info-600 hover:bg-info-700`}>
            <IconBox name="chat" />
            Text owner
          </a>
        )}
        <button
          type="button"
          onClick={finder.sendMyLocation}
          disabled={location !== 'idle'}
          className={`${BIG} bg-accent-600 hover:bg-accent-700`}
        >
          <IconBox name={location === 'shared' ? 'check' : 'pin'} />
          {location === 'asking' ? 'Getting your location' : location === 'shared' ? 'Location sent' : 'Send my location'}
        </button>
        {/* MODIFY: a new big button copies this one with another colour, icon and onClick */}
        <button type="button" onClick={() => finder.openSheet()} className={`${BIG} bg-violet-700 hover:bg-violet-800`}>
          <IconBox name="paw" />I found this pet
        </button>
      </div>
      {whatsApp && (
        <a href={whatsApp} target="_blank" rel="noreferrer" className="btn-outline w-full">
          <Emoji name="chat" size={18} decorative />
          Message the owner on WhatsApp
        </a>
      )}
      <div aria-live="polite" className="space-y-2">
        {finder.sent && (
          <p className="flex items-center gap-2 rounded-2xl bg-mint-100 px-4 py-3 font-semibold text-brand-900">
            <Emoji name="check" size={20} decorative />
            Thank you. The owner has your message.
          </p>
        )}
        {finder.notice && <p className="rounded-2xl bg-danger-50 px-4 py-3 text-sm font-semibold text-danger-700">{finder.notice}</p>}
        {preview && <p className="text-sm text-slate-600">This is a preview. Nothing is sent from here.</p>}
      </div>
    </section>
  );
}
