import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Branch, Building, Floor } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { groupNameProblem } from '../groupName';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';

/** "Main · 2nd floor" for a room, or "—" when it has no building (D-189). */
export function placeLabel(branch: Branch, buildingId?: string | null, floorId?: string | null): string {
  const building = branch.buildings?.find((b) => b.id === buildingId);
  if (!building) return '—';
  const floor = building.floors.find((f) => f.id === floorId);
  return floor ? `${building.name} · ${floor.name}` : building.name;
}

/**
 * Buildings of a branch and their floors (map items 3.7, 3.8, D-189). Both are optional: a room may stay directly in
 * its branch. A building with floors or rooms, or a floor with rooms, cannot be deleted.
 */
export function BuildingsPanel({ branch, manage, onChange }: { branch: Branch; manage: boolean; onChange: () => void }) {
  const buildings = branch.buildings ?? [];
  const [adding, setAdding] = useState(false);
  if (buildings.length === 0 && !manage) return null;
  return (
    <div className="mb-4" aria-label={`Buildings of ${branch.name}`} role="group">
      <div className="mb-2 flex flex-wrap items-center gap-2">
        <h3 className="text-sm font-semibold">Buildings and floors</h3>
        {manage && (
          <Button size="sm" variant="outline" onClick={() => setAdding(true)}
            aria-label={`Add building to ${branch.name}`}>Add building…</Button>
        )}
      </div>
      {buildings.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          No buildings. Rooms can stay directly in the branch; add buildings and floors when the branch has several.
        </p>
      ) : (
        <ul className="grid gap-2">
          {buildings.map((b) => (
            <BuildingRow key={b.id} building={b} branch={branch} manage={manage} onChange={onChange} />
          ))}
        </ul>
      )}
      {adding && (
        <NameLevelDialog title={`New building in ${branch.name}`} withLevel={false} onClose={() => setAdding(false)}
          onDone={onChange} taken="This branch already has a building with this name."
          save={(name) => api.createBuilding(branch.id, name).then((b) => `Building ${b.name} added.`)} />
      )}
    </div>
  );
}

function BuildingRow({ building, branch, manage, onChange }: {
  building: Building; branch: Branch; manage: boolean; onChange: () => void;
}) {
  const toast = useToast();
  const [open, setOpen] = useState<null | 'rename' | 'floor' | { floor: Floor }>(null);
  const rooms = branch.rooms.filter((r) => r.buildingId === building.id).length;

  async function removeBuilding() {
    try {
      await api.deleteBuilding(building.id);
      toast('success', `Building ${building.name} deleted.`);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'state_conflict'
        ? `${building.name} still has ${failure.field === 'floors' ? 'floors' : 'rooms'}. Move or delete them first.`
        : describeError(failure));
    }
    onChange();
  }

  async function removeFloor(floor: Floor) {
    try {
      await api.deleteFloor(floor.id);
      toast('success', `Floor ${floor.name} deleted.`);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'state_conflict'
        ? `${floor.name} still has rooms. Move them first.` : describeError(failure));
    }
    onChange();
  }

  return (
    <li className="rounded-md border p-3" aria-label={`Building ${building.name}`}>
      <div className="flex flex-wrap items-center gap-2">
        <strong>{building.name}</strong>
        <span className="text-sm text-muted-foreground">
          {building.floors.length} {building.floors.length === 1 ? 'floor' : 'floors'}, {rooms} {rooms === 1 ? 'room' : 'rooms'}
        </span>
        {manage && (
          <span className="ml-auto flex flex-wrap gap-2">
            <Button size="sm" variant="outline" onClick={() => setOpen('floor')}
              aria-label={`Add floor to ${building.name}`}>Add floor…</Button>
            <Button size="sm" variant="outline" onClick={() => setOpen('rename')}
              aria-label={`Rename building ${building.name}`}>Rename…</Button>
            <Button size="sm" variant="destructive" onClick={removeBuilding}
              disabled={rooms > 0 || building.floors.length > 0}
              title={rooms > 0 || building.floors.length > 0 ? 'Only an empty building can be deleted' : undefined}
              aria-label={`Delete building ${building.name}`}>Delete</Button>
          </span>
        )}
      </div>
      {building.floors.length > 0 && (
        <ul className="mt-2 flex flex-wrap gap-2" aria-label={`Floors of ${building.name}`}>
          {building.floors.map((f) => {
            const inFloor = branch.rooms.filter((r) => r.floorId === f.id).length;
            return (
              <li key={f.id} className="flex items-center gap-1 rounded-full border px-3 py-1 text-sm">
                <span>{f.name}</span>
                <span className="text-muted-foreground">({inFloor})</span>
                {manage && (
                  <>
                    <button type="button" className="ml-1 underline" onClick={() => setOpen({ floor: f })}
                      aria-label={`Change floor ${f.name}`}>change</button>
                    {inFloor === 0 && (
                      <button type="button" className="ml-1 text-destructive underline" onClick={() => removeFloor(f)}
                        aria-label={`Delete floor ${f.name}`}>delete</button>
                    )}
                  </>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {open === 'rename' && (
        <NameLevelDialog title="Rename building" initialName={building.name} withLevel={false}
          onClose={() => setOpen(null)} onDone={onChange} taken="Another building of this branch has this name."
          save={(name) => api.renameBuilding(building.id, name, building.revision).then(() => `Building renamed to ${name}.`)} />
      )}
      {open === 'floor' && (
        <NameLevelDialog title={`New floor in ${building.name}`} withLevel initialLevel={nextLevel(building)}
          onClose={() => setOpen(null)} onDone={onChange} taken="This building already has a floor with this name."
          save={(name, level) => api.createFloor(building.id, name, level).then((f) => `Floor ${f.name} added.`)} />
      )}
      {open !== null && typeof open === 'object' && (
        <NameLevelDialog title="Change floor" withLevel initialName={open.floor.name} initialLevel={open.floor.level}
          onClose={() => setOpen(null)} onDone={onChange} taken="Another floor of this building has this name."
          save={(name, level) => api.changeFloor(open.floor.id, name, level, open.floor.revision).then(() => `Floor ${name} saved.`)} />
      )}
    </li>
  );
}

function nextLevel(building: Building): number {
  return building.floors.length === 0 ? 1 : Math.min(200, Math.max(...building.floors.map((f) => f.level)) + 1);
}

/** Name (and for a floor its level, -10 to 200) in a dialog; 409 already_exists shows `taken`. */
function NameLevelDialog({ title, initialName = '', withLevel, initialLevel = 0, save, taken, onClose, onDone }: {
  title: string;
  initialName?: string;
  withLevel: boolean;
  initialLevel?: number;
  save: (name: string, level: number) => Promise<string>;
  taken: string;
  onClose: () => void;
  onDone: () => void;
}) {
  const toast = useToast();
  const [name, setName] = useState(initialName);
  const [level, setLevel] = useState(String(initialLevel));
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    let issue = groupNameProblem(name);
    const number = Number(level);
    if (!issue && withLevel && (!/^-?\d+$/.test(level.trim()) || number < -10 || number > 200)) {
      issue = 'The level is a whole number from -10 to 200 (0 is the ground floor).';
    }
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      toast('success', await save(name, number));
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onDone();
      setProblem(failure instanceof ApiError && failure.code === 'already_exists' ? taken : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={title} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>Name</span>
          <Input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} aria-invalid={!!problem} />
        </Field>
        {withLevel && (
          <Field className="mt-3">
            <span>Level (0 ground floor, negative below ground)</span>
            <Input inputMode="numeric" value={level} onChange={(e) => setLevel(e.target.value)} />
          </Field>
        )}
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>Cancel</Button>
          <Button type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save'}</Button>
        </div>
      </form>
    </Dialog>
  );
}
