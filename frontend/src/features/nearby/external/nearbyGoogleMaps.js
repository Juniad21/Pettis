// Loads the Google Maps script once.
// Feature: Nearby Services.
// Loads the Google Maps JavaScript API once (Nearby Services Map). Only the browser key
// (NEXT_PUBLIC_GOOGLE_MAPS_API_KEY, referrer-restricted) is used here. Place data never comes from the browser:
// it is fetched by the backend with its own server key.

const CALLBACK = '__pettisNearbyMapsReady';
let loading = null;
const authListeners = new Set();

/** Resolves with window.google once the script is ready. Rejects (and allows a retry) if it fails to load. */
export function loadGoogleMaps(apiKey) {
  if (typeof window === 'undefined') return Promise.reject(new Error('No window'));
  if (window.google?.maps?.Map) return Promise.resolve(window.google);
  if (loading) return loading;

  // Google calls this global when the key is rejected (wrong referrer, API not enabled, billing...)
  window.gm_authFailure = () => authListeners.forEach((fn) => fn());

  loading = new Promise((resolve, reject) => {
    window[CALLBACK] = () => resolve(window.google);
    const script = document.createElement('script');
    const params = new URLSearchParams({ key: apiKey, v: 'weekly', callback: CALLBACK });
    script.src = `https://maps.googleapis.com/maps/api/js?${params.toString()}`;
    script.async = true;
    script.onerror = () => {
      loading = null;
      script.remove();
      reject(new Error('Google Maps script failed to load'));
    };
    document.head.appendChild(script);
  });
  return loading;
}

/** Calls fn when Google reports an auth failure. Returns an unsubscribe function. */
export function onGoogleMapsAuthFailure(fn) {
  authListeners.add(fn);
  return () => authListeners.delete(fn);
}
