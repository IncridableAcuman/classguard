import { useState } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Branch, Department, Room } from '../api/types';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { NativeSelect } from '../components/ui/native-select';
import { placeLabel } from './BuildingsPanel';
import { t } from '../i18n';

/**
 * Where a room is (map section 3): a building and floor of its own branch, both optional (D-189), and its department
 * (D-190). The website rules of the room do not depend on either (D-191).
 */
export function RoomPlaceSection({ room, branch, departments, manage, onChange }: {
  room: Room;
  branch: Branch | undefined;
  departments: Department[];
  manage: boolean;
  onChange: () => void;
}) {
  const toast = useToast();
  const [building, setBuilding] = useState(room.buildingId ?? '');
  const [floor, setFloor] = useState(room.floorId ?? '');
  const [department, setDepartment] = useState(room.departmentId ?? '');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const buildings = branch?.buildings ?? [];
  const floors = buildings.find((b) => b.id === building)?.floors ?? [];
  const departmentName = departments.find((d) => d.id === room.departmentId)?.name;
  const placeChanged = building !== (room.buildingId ?? '') || floor !== (room.floorId ?? '');
  const departmentChanged = department !== (room.departmentId ?? '');

  async function save() {
    setBusy(true);
    setProblem(null);
    try {
      if (placeChanged) {
        await api.placeRoom(room.id, building || null, floor || null, room.revision);
      }
      if (departmentChanged) {
        if (department) {
          await api.changeDepartmentRooms(department, { add: [room.id] });
        } else if (room.departmentId) {
          await api.changeDepartmentRooms(room.departmentId, { remove: [room.id] });
        }
      }
      toast('success', t('Place of {name} saved.', { name: room.name }));
      onChange();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') {
        setProblem(t('Someone else changed this room in the meantime. The page shows the new state; choose again.'));
        onChange();
      } else {
        setProblem(describeError(failure));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" className="mt-5" aria-labelledby="room-place-title">
      <CardHeader>
        <h2 id="room-place-title">{t('Place and department')}</h2>
      </CardHeader>
      {!manage ? (
        <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-1 text-sm">
          <dt className="text-muted-foreground">{t('Building · floor')}</dt>
          <dd>{branch ? placeLabel(branch, room.buildingId, room.floorId) : '—'}</dd>
          <dt className="text-muted-foreground">{t('Department')}</dt>
          <dd>{departmentName ?? '—'}</dd>
        </dl>
      ) : (
        <>
          <div className="grid gap-x-4 sm:grid-cols-3">
            <Field>
              <span>{t('Building')}</span>
              <NativeSelect value={building} disabled={busy || buildings.length === 0}
                onChange={(e) => { setBuilding(e.target.value); setFloor(''); }}>
                <option value="">{buildings.length === 0 ? t('No buildings in this branch') : t('Directly in the branch')}</option>
                {buildings.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
              </NativeSelect>
            </Field>
            <Field>
              <span>{t('Floor')}</span>
              <NativeSelect value={floor} disabled={busy || !building || floors.length === 0}
                onChange={(e) => setFloor(e.target.value)}>
                <option value="">{building ? t('No floor') : t('Choose a building first')}</option>
                {floors.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
              </NativeSelect>
            </Field>
            <Field>
              <span>{t('Department')}</span>
              <NativeSelect value={department} disabled={busy} onChange={(e) => setDepartment(e.target.value)}>
                <option value="">{t('No department')}</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </NativeSelect>
            </Field>
          </div>
          <p className="text-sm text-muted-foreground">
            {t('The place and the department are for order and filters; the website rules of the room stay the same.')}
          </p>
          {problem && <FormError>{problem}</FormError>}
          <div className="mt-3 flex justify-end">
            <Button onClick={save} disabled={busy || (!placeChanged && !departmentChanged)}>
              {busy ? t('Saving…') : t('Save place')}
            </Button>
          </div>
        </>
      )}
    </Card>
  );
}
