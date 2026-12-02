import { useEffect } from 'react';

/**
 * Presentation only: elements marked data-reveal fade and slide up the first time they scroll into view.
 * Nothing is hidden when the browser lacks IntersectionObserver or the person prefers reduced motion.
 * Pass the values that add new marked elements (for example the loaded list) as deps.
 */
export default function useReveal(deps) {
  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return undefined;
    if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return undefined;
    const pending = [...document.querySelectorAll('[data-reveal]:not(.revealed)')];
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('revealed');
          observer.unobserve(entry.target);
        }
      });
    }, { rootMargin: '0px 0px -8% 0px' });
    pending.forEach((el) => { el.classList.add('reveal'); observer.observe(el); });
    // On re-run or unmount, nothing stays hidden: unrevealed elements drop the hidden state until observed again.
    return () => {
      observer.disconnect();
      pending.forEach((el) => { if (!el.classList.contains('revealed')) el.classList.remove('reveal'); });
    };
  }, deps); // eslint-disable-line react-hooks/exhaustive-deps
}
