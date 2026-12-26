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
          <h1 id="structure-title">Structure</h1>
          <p className="text-muted-foreground">
            Branches, buildings, floors and rooms of {me?.organization?.name ?? 'the organization'} with their computers.
          </p>
        </div>
      </PageHeader>
      <Card className="mb-5">
        <Field className="mb-0 max-w-sm">
          <span>Department</span>
          <NativeSelect value={department} onChange={(e) => setDepartment(e.target.value)}>
            <option value="">All departments</option>
            {(departments.data?.items ?? []).map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </NativeSelect>
        </Field>
      </Card>
      {branches.loading && !branches.data ? (
        <Loading label="Loading structure" />
      ) : branches.error ? (
        <ErrorState message={describeError(branches.error)} onRetry={branches.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No branches yet">Create branches and rooms on the Rooms page.</EmptyState>
      ) : (
        <Card>
          <p className="mb-3 text-sm text-muted-foreground">{total} {total === 1 ? 'computer' : 'computers'} shown</p>
          <ul role="tree" aria-label="Organization structure" className="grid gap-3">
            {items.map((b) => <BranchNode key={b.id} branch={b} shown={shown} />)}
          </ul>
        </Card>
      )}
    </section>
  );
}

function count(rooms: Room[]): string {
  const devices = rooms.reduce((n, r) => n + r.deviceCount, 0);
  return `${rooms.length} ${rooms.length === 1 ? 'room' : 'rooms'}, ${devices} ${devices === 1 ? 'computer' : 'computers'}`;
}

function BranchNode({ branch, shown }: { branch: Branch; shown: (r: Room) => boolean }) {
  const rooms = branch.rooms.filter(shown);
  const direct = rooms.filter((r) => !r.buildingId);
  return (
    <li role="treeitem" aria-expanded="true" aria-label={`Branch ${branch.name}`}>
      <div className="font-semibold">{branch.name} <span className="font-normal text-sm text-muted-foreground">· {count(rooms)}</span></div>
      <ul role="group" className="ml-5 mt-1 grid gap-1 border-l pl-4">
        {(branch.buildings ?? []).map((building) => {
          const inBuilding = rooms.filter((r) => r.buildingId === building.id);
          const noFloor = inBuilding.filter((r) => !r.floorId);
          return (
            <li key={building.id} role="treeitem" aria-expanded="true" aria-label={`Building ${building.name}`}>
              <div className="font-medium">{building.name} <span className="font-normal text-sm text-muted-foreground">· {count(inBuilding)}</span></div>
              <ul role="group" className="ml-5 mt-1 grid gap-1 border-l pl-4">
                {building.floors.map((floor) => {
                  const onFloor = inBuilding.filter((r) => r.floorId === floor.id);
                  return (
                    <li key={floor.id} role="treeitem" aria-expanded="true" aria-label={`Floor ${floor.name}`}>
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
        <li key={r.id} role="treeitem" aria-label={`Room ${r.name}`}>
          <Link to={`/rooms/${r.id}`}>{r.name}</Link>{' '}
          <span className="text-sm text-muted-foreground">· {r.deviceCount} {r.deviceCount === 1 ? 'computer' : 'computers'}</span>
        </li>
      ))}
    </ul>
  );
}
