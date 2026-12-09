import { Link } from 'react-router-dom';
import Icon from './Icon';

/** Small back button at the top-left of the sign-in, register and forgot-password pages: returns to the rooms page. */
export default function BackHome() {
  return (
    <Link to="/" className="back-home" aria-label="Back to rooms" title="Back to rooms">
      <Icon name="chevron" />
    </Link>
  );
}
