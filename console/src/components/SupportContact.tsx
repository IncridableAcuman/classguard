import { Mail, MessageCircle, Phone } from 'lucide-react';
import { operationsApi, type SupportContact } from '../api/operations';
import { t } from '../i18n';
import { useLoad } from './useLoad';

export function hasSupport(s: SupportContact | null | undefined): s is SupportContact {
  return !!s && !!(s.name || s.email || s.phone || s.link);
}

/** Map 18.1 (D-268): whom to contact for help, as the Platform Operator set it. Nothing when it is not set. */
export function SupportContactInfo({ support, className }: { support: SupportContact | null | undefined; className?: string }) {
  if (!hasSupport(support)) return null;
  return (
    <div className={className} data-testid="support-contact">
      <p className="font-medium">{support.name ? t('Help: {name}', { name: support.name }) : t('Help')}</p>
      <ul className="mt-1 flex flex-wrap justify-center gap-x-4 gap-y-1">
        {support.phone && (
          <li className="inline-flex items-center gap-1">
            <Phone className="size-3" aria-hidden="true" />
            <a href={`tel:${support.phone.replace(/[^+0-9]/g, '')}`}>{support.phone}</a>
          </li>
        )}
        {support.email && (
          <li className="inline-flex items-center gap-1">
            <Mail className="size-3" aria-hidden="true" />
            <a href={`mailto:${support.email}`}>{support.email}</a>
          </li>
        )}
        {support.link && (
          <li className="inline-flex items-center gap-1">
            <MessageCircle className="size-3" aria-hidden="true" />
            <a href={support.link} target="_blank" rel="noopener noreferrer">{support.link.replace(/^https:\/\//, '')}</a>
          </li>
        )}
      </ul>
    </div>
  );
}

/** The support contact for pages without a session (sign-in); a failed load shows nothing. */
export function PublicSupportContact({ className }: { className?: string }) {
  const load = useLoad((signal) => operationsApi.publicSettings(signal), []);
  return <SupportContactInfo support={load.data?.support} className={className} />;
}
