// The product picture flies into the cart.
// Feature: Marketplace.

const CURVE_STEPS = 16;

/**
 * Copies the product's picture and moves the copy along an arc to the cart button, getting smaller on the way.
 * The arc is a quadratic Bezier curve: start, a point high above the middle, and the cart.
 * Only a nice extra: if a part is missing, or the reader wants less motion, nothing happens.
 */
export function flyToCart(productId) {
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  const picture = document.querySelector(`[data-product="${productId}"] img`);
  const cart = document.querySelector('[data-cart-target]');
  if (!picture || !cart) return;

  const from = picture.getBoundingClientRect();
  const to = cart.getBoundingClientRect();
  const dx = to.left + to.width / 2 - (from.left + from.width / 2);
  const dy = to.top + to.height / 2 - (from.top + from.height / 2);
  const top = { x: dx / 2, y: Math.min(dy, 0) - 160 };

  const copy = picture.cloneNode();
  copy.alt = '';
  Object.assign(copy.style, {
    position: 'fixed', left: `${from.left}px`, top: `${from.top}px`, width: `${from.width}px`, height: `${from.height}px`,
    objectFit: 'contain', zIndex: 70, pointerEvents: 'none', opacity: 1,
  });
  document.body.append(copy);

  const steps = Array.from({ length: CURVE_STEPS + 1 }, (_, i) => {
    const t = i / CURVE_STEPS;
    const x = 2 * (1 - t) * t * top.x + t * t * dx;
    const y = 2 * (1 - t) * t * top.y + t * t * dy;
    return { transform: `translate(${x}px, ${y}px) scale(${1 - 0.88 * t}) rotate(${t * 200}deg)`, borderRadius: `${t * 50}%`, opacity: t < 0.85 ? 1 : 0.5 };
  });
  const done = () => copy.remove();
  copy.animate(steps, { duration: 750, easing: 'ease-in' }).finished.then(() => {
    done();
    cart.animate([{ transform: 'scale(1)' }, { transform: 'scale(1.3)' }, { transform: 'scale(0.94)' }, { transform: 'scale(1)' }], { duration: 360 });
  }, done);
}
