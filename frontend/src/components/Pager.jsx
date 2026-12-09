/**
 * Previous / Next paging for a paged list ({ page, totalPages } from the API, page counted from 0). Same look as the
 * Activity Log pager. Hidden when everything fits on one page; both buttons wait while a page is loading.
 */
export default function Pager({ page, totalPages, busy = false, onPage, label = 'Pages' }) {
  if (!totalPages || totalPages <= 1) return null;
  return (
    <nav className="pager" aria-label={label}>
      <button type="button" className="outline" disabled={busy || page === 0} onClick={() => onPage(page - 1)}>Previous</button>
      <span aria-live="polite">Page {page + 1} of {totalPages}</span>
      <button type="button" className="outline" disabled={busy || page + 1 >= totalPages} onClick={() => onPage(page + 1)}>Next</button>
    </nav>
  );
}
