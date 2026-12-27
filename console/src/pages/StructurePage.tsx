import { useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { Branch, Room } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { t } from '../i18n';

/**
 * The organization as a tree (map item 3.12): branch → building → floor → room, with rooms that stay directly in a
 * branch or building, the computers of each room, and a filter by department (D-189, D-190). Read only; changes are
 * made on the rooms, room and department pages.
 */
export function StructurePage() {
  const { me } = useAuth();
  const branches = useLoad((signal) => api.branches(signal), []);
  const departments = useLoad((signal) => api.departments(signal), []);
  const [department, setDepartment] = useState('');
  const shown = (r: Room) => !department || r.departmentId === department;
  const items = branches.data?.items ?? [];
  const total = items.reduce((n, b) => n + b.rooms.filter(shown).reduce((m, r) => m + r.deviceCount, 0), 0);

  return (
    <section aria-labelledby="structure-title">
      <PageHeader>
        <div>
          <h1 id="structure-title">{t('Structure')}</h1>
          <p className="text-muted-foreground">
            {t('Branches, buildings, floors and rooms of {name} with their computers.', {
              name: me?.organization?.name ?? t('the organization'),
            })}
          </p>
        </div>
      </PageHeader>
      <Card className="mb-5">
        <Field className="mb-0 max-w-sm">
          <span>{t('Department')}</span>
          <NativeSelect value={department} onChange={(e) => setDepartment(e.target.value)}>
            <option value="">{t('All departments')}</option>
            {(departments.data?.items ?? []).map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </NativeSelect>
        </Field>
      </Card>
      {branches.loading && !branches.data ? (
        <Loading label={t('Loading structure')} />
      ) : branches.error ? (
        <ErrorState message={describeError(branches.error)} onRetry={branches.reload} />
      ) : items.length === 0 ? (
        <EmptyState title={t('No branches yet')}>{t('Create branches and rooms on the Rooms page.')}</EmptyState>
      ) : (
        <Card>
          <p className="mb-3 text-sm text-muted-foreground">{total === 1 ? t('{count} computer shown', { count: total }) : t('{count} computers shown', { count: total })}</p>
          <ul role="tree" aria-label={t('Organization structure')} className="grid gap-3">
            {items.map((b) => <BranchNode key={b.id} branch={b} shown={shown} />)}
          </ul>
        </Card>
      )}
    </section>
  );
}

function count(rooms: Room[]): string {
  const devices = rooms.reduce((n, r) => n + r.deviceCount, 0);
  return `${roomCount(rooms.length)}, ${computerCount(devices)}`;
}

function roomCount(count: number): string {
  return count === 1 ? t('{count} room', { count }) : t('{count} rooms', { count });
}

function computerCount(count: number): string {
  return count === 1 ? t('{count} computer', { count }) : t('{count} computers', { count });
}

function BranchNode({ branch, shown }: { branch: Branch; shown: (r: Room) => boolean }) {
  const rooms = branch.rooms.filter(shown);
  const direct = rooms.filter((r) => !r.buildingId);
  return (
    <li role="treeitem" aria-expanded="true" aria-label={t('Branch {name}', { name: branch.name })}>
      <div className="font-semibold">{branch.name} <span className="font-normal text-sm text-muted-foreground">· {count(rooms)}</span></div>
      <ul role="group" className="ml-5 mt-1 grid gap-1 border-l pl-4">
        {(branch.buildings ?? []).map((building) => {
          const inBuilding = rooms.filter((r) => r.buildingId === building.id);
          const noFloor = inBuilding.filter((r) => !r.floorId);
          return (
            <li key={building.id} role="treeitem" aria-expanded="true" aria-label={t('Building {name}', { name: building.name })}>
              <div className="font-medium">{building.name} <span className="font-normal text-sm text-muted-foreground">· {count(inBuilding)}</span></div>
              <ul role="group" className="ml-5 mt-1 grid gap-1 border-l pl-4">
                {building.floors.map((floor) => {
                  const onFloor = inBuilding.filter((r) => r.floorId === floor.id);
                  return (
                    <li key={floor.id} role="treeitem" aria-expanded="true" aria-label={t('Floor {name}', { name: floor.name })}>
                      <div>{floor.name} <span className="text-sm text-muted-foreground">· {count(onFloor)}</span></div>
                      <RoomList rooms={onFloor} />
                    </li>
                  );
                })}
                {noFloor.length > 0 && <li role="none"><RoomList rooms={noFloor} /></li>}
              </ul>
            </li>
          );
        })}
        {direct.length > 0 && <li role="none"><RoomList rooms={direct} /></li>}
      </ul>
    </li>
  );
}

function RoomList({ rooms }: { rooms: Room[] }) {
  if (rooms.length === 0) return null;
  return (
    <ul role="group" className="ml-5 grid gap-0.5 pl-4">
      {rooms.map((r) => (
        <li key={r.id} role="treeitem" aria-label={t('Room {name}', { name: r.name })}>
          <Link to={`/rooms/${r.id}`}>{r.name}</Link>{' '}
          <span className="text-sm text-muted-foreground">· {computerCount(r.deviceCount)}</span>
        </li>
      ))}
    </ul>
  );
}
