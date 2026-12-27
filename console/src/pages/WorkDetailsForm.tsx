import { useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import type { WorkDetails } from '../api/users';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { t } from '../i18n';

/** Same rule as the server (D-194): an optional +, digits, spaces, hyphens and brackets, 5 to 32 characters. */
const PHONE = /^\+?[0-9][0-9 ()-]{3,30}[0-9]$/;

/** Job title and work phone (map 4.12, D-194); an empty field clears the value. */
export function WorkDetailsForm({
  details,
  label,
  onSave,
  disabled,
}: {
  details: WorkDetails;
  label: string;
  onSave: (jobTitle: string, workPhone: string) => Promise<void>;
  disabled?: boolean;
}) {
  const [jobTitle, setJobTitle] = useState(details.jobTitle ?? '');
  const [workPhone, setWorkPhone] = useState(details.workPhone ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const changed = jobTitle.trim() !== (details.jobTitle ?? '') || workPhone.trim() !== (details.workPhone ?? '');

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    const phone = workPhone.trim();
    if (phone && !PHONE.test(phone)) {
      setError(t('Write the phone with digits, and if needed +, spaces, hyphens or brackets (5 to 32 characters).'));
      return;
    }
    setBusy(true);
    try {
      await onSave(jobTitle.trim(), phone);
    } catch (failure) {
      setError(
        failure instanceof ApiError && failure.field === 'workPhone'
          ? t('The server refused this phone number.')
          : failure instanceof ApiError && failure.field === 'jobTitle'
            ? t('The job title needs at most 100 characters and no line breaks.')
            : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate aria-label={label}>
      <div className="grid gap-x-4 sm:grid-cols-2">
        <Field>
          <span>{t('Job title')}</span>
          <Input
            value={jobTitle}
            onChange={(e) => setJobTitle(e.target.value)}
            maxLength={100}
            placeholder={t("For example: Informatika o'qituvchisi")}
            disabled={disabled || busy}
          />
        </Field>
        <Field>
          <span>{t('Work phone')}</span>
          <Input
            type="tel"
            value={workPhone}
            onChange={(e) => setWorkPhone(e.target.value)}
            maxLength={32}
            placeholder="+998 90 123-45-67"
            disabled={disabled || busy}
          />
        </Field>
      </div>
      {error && <FormError>{error}</FormError>}
      <div className="flex justify-end">
        <Button type="submit" disabled={disabled || busy || !changed}>
          {busy ? t('Saving…') : t('Save work details')}
        </Button>
      </div>
    </form>
  );
}
