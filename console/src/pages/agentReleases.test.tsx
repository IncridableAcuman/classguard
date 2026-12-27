import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import {
  debCommand, installerVersionOk, msiCommand, nextStage, parseSignedRelease, type AgentInstaller, partBase64, type AgentRelease, type ReleaseCounts, type ReleaseOverview,
} from '../api/agentReleases';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };
const ZERO: ReleaseCounts = { fetched: 0, installing: 0, confirmed: 0, rolledBack: 0, refused: 0, noAnswer: 0 };

function release(overrides: Partial<AgentRelease> = {}): AgentRelease {
  return {
    id: 'r-1', version: '1.4.0', os: 'windows', arch: 'amd64', keyId: 'primary', size: 5, sha256: 'a'.repeat(64),
    downgradeAllowed: false, notes: null, state: 'registered', stage: 0, stageStartedAt: null, nextStageFrom: null,
    repeated: false, stopReason: null, stoppedAt: null, createdAt: '2026-12-27T08:00:00Z', createdByName: 'Op',
    revision: 3, partsExpected: 1, partsStored: 1, stageCounts: ZERO, totalCounts: ZERO, ...overrides,
  };
}

function overview(items: AgentRelease[]): ReleaseOverview {
  return {
    items,
    keys: [{ keyId: 'primary', publicKey: 'PUB', changedAt: '2026-12-26T08:00:00Z', changedByName: 'Op' }],
    versionsInUse: [{ version: '1.3.0', devices: 40 }],
    partSize: 2,
  };
}

describe('agent release rules', () => {
  it('read release.json, the next stage and file parts', async () => {
    expect(parseSignedRelease('{"keyId":"primary","description":"ZA==","signature":"c2k="}'))
      .toEqual({ keyId: 'primary', description: 'ZA==', signature: 'c2k=' });
    expect(parseSignedRelease('{"keyId":1}')).toBeNull();
    expect(parseSignedRelease('not json')).toBeNull();
    expect(nextStage(release())).toBe(5);
    expect(nextStage(release({ state: 'rolling', stage: 5 }))).toBe(25);
    expect(nextStage(release({ state: 'rolling', stage: 25 }))).toBe(100);
    expect(nextStage(release({ state: 'rolling', stage: 100 }))).toBeNull();
    expect(nextStage(release({ state: 'stopped', stage: 5 }))).toBeNull();
    const file = new Blob([new Uint8Array([1, 2, 3, 4, 5])]);
    expect(await partBase64(file, 0, 2)).toBe('AQI=');
    expect(await partBase64(file, 2, 2)).toBe('BQ==');
    expect(installerVersionOk('0.2.0')).toBe(true);
    expect(installerVersionOk('255.255.65535')).toBe(true);
    expect(installerVersionOk('256.0.0')).toBe(false);
    expect(installerVersionOk('1.2')).toBe(false);
    expect(msiCommand('A.msi', 'X')).toBe('msiexec /i A.msi /qn ROOMCODE=X');
    expect(debCommand('a_1.0.0_amd64.deb', 'X')).toBe('sudo CLASSGUARD_ROOM_CODE=X apt install ./a_1.0.0_amd64.deb');
  });
});

describe('agent releases page (map 6.10, 6.11)', () => {
  it('shows keys, versions in use and a rolling release with its counts', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/agent-releases': { status: 200, body: overview([release({
        state: 'rolling', stage: 5, stageStartedAt: '2026-12-27T08:00:00Z', nextStageFrom: '2026-12-28T08:00:00Z',
        stageCounts: { ...ZERO, fetched: 3, confirmed: 2, noAnswer: 1 }, totalCounts: { ...ZERO, fetched: 3, confirmed: 2 },
      })]) },
    });
    renderAt('/agent-releases');
    const keys = await screen.findByRole('region', { name: 'Update keys' });
    expect(within(keys).getByText('PUB')).toBeInTheDocument();
    expect(within(keys).getByText('Not entered')).toBeInTheDocument();
    expect(screen.getByText('1.3.0: 40 computers')).toBeInTheDocument();
    const card = screen.getByRole('region', { name: 'Release 1.4.0 · windows-amd64' });
    expect(within(card).getByText('Rolling out')).toBeInTheDocument();
    expect(within(card).getByText('Stage 5%')).toBeInTheDocument();
    expect(within(card).getByRole('button', { name: 'Start stage 25%' })).toBeInTheDocument();
    expect(within(card).getByRole('button', { name: 'Stop' })).toBeInTheDocument();
  });

  it('confirms the computers without an answer before the next stage', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/agent-releases': { status: 200, body: overview([release({
        state: 'rolling', stage: 5, stageCounts: { ...ZERO, fetched: 4, noAnswer: 2 },
      })]) },
      'POST /api/v1/agent-releases/r-1/stage': { status: 200, body: release({ state: 'rolling', stage: 25 }) },
    });
    renderAt('/agent-releases');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Start stage 25%' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByRole('textbox'), '1');
    await user.click(within(dialog).getByRole('button', { name: 'Start stage 25%' }));
    expect(within(dialog).getByText('Enter the number of computers without an answer: 2.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/agent-releases/r-1/stage')).toHaveLength(0);
    await user.clear(within(dialog).getByRole('textbox'));
    await user.type(within(dialog).getByRole('textbox'), '2');
    await user.click(within(dialog).getByRole('button', { name: 'Start stage 25%' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/agent-releases/r-1/stage')[0]?.body)
      .toEqual({ stage: 25, revision: 3, confirmedNoAnswer: 2 }));
  });

  it('stops with a reason and shows a refusal of the server', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/agent-releases': { status: 200, body: overview([release({ state: 'rolling', stage: 25 })]) },
      'POST /api/v1/agent-releases/r-1/stop': error(409, 'revision_conflict', 'revision'),
    });
    renderAt('/agent-releases');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Stop' }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Stop the rollout' }));
    expect(within(dialog).getByText('Enter a reason of at most 500 characters.')).toBeInTheDocument();
    await user.type(within(dialog).getByRole('textbox'), 'Crashes on start');
    await user.click(within(dialog).getByRole('button', { name: 'Stop the rollout' }));
    expect(await within(dialog).findByText('Changed by someone else. Refresh and try again.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/agent-releases/r-1/stop')[0]?.body).toEqual({ reason: 'Crashes on start', revision: 3 });
  });

  it('registers a signed release and sends the program file in parts', async () => {
    const created = release({ state: 'uploading', partsExpected: 3, partsStored: 0 });
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/agent-releases': { status: 200, body: overview([]) },
      'POST /api/v1/agent-releases': { status: 201, body: created },
      'PUT /api/v1/agent-releases/r-1/parts/0': { status: 204 },
      'PUT /api/v1/agent-releases/r-1/parts/1': { status: 204 },
      'PUT /api/v1/agent-releases/r-1/parts/2': { status: 204 },
      'POST /api/v1/agent-releases/r-1/completion': { status: 200, body: release() },
    });
    renderAt('/agent-releases');
    const user = userEvent.setup();
    expect(await screen.findByText('No agent releases')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Add release' }));
    const dialog = screen.getByRole('dialog');
    const signed = new File(['{"keyId":"primary","description":"ZA==","signature":"c2k="}'], 'release.json',
      { type: 'application/json' });
    const program = new File([new Uint8Array([1, 2, 3, 4, 5])], 'classguard-agent.exe');
    await user.upload(within(dialog).getByLabelText('Signed description (release.json)'), signed);
    await user.upload(within(dialog).getByLabelText('Program file'), program);
    await user.type(within(dialog).getByLabelText('Notes (optional)'), 'Fixes the clock');
    await user.click(within(dialog).getByRole('button', { name: 'Add' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/agent-releases/r-1/completion')).toHaveLength(1));
    expect(s.callsTo('POST /api/v1/agent-releases')[0]?.body)
      .toEqual({ keyId: 'primary', description: 'ZA==', signature: 'c2k=', notes: 'Fixes the clock' });
    expect(s.callsTo('PUT /api/v1/agent-releases/r-1/parts/0')[0]?.body).toEqual({ data: 'AQI=' });
    expect(s.callsTo('PUT /api/v1/agent-releases/r-1/parts/2')[0]?.body).toEqual({ data: 'BQ==' });
  });

  it('uploads the Windows installer in parts and shows it as ready (map 6.4)', async () => {
    let items: unknown[] = [];
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/agent-releases': { status: 200, body: overview([]) },
      'GET /api/v1/agent-installers': () => ({ status: 200, body: { items, partSize: 2 } }),
      'POST /api/v1/agent-installers': { status: 201, body: installer({ state: 'uploading', partsExpected: 2 }) },
      'PUT /api/v1/agent-installers/i-1/parts/0': { status: 204 },
      'PUT /api/v1/agent-installers/i-1/parts/1': { status: 204 },
      'POST /api/v1/agent-installers/i-1/completion': () => {
        items = [installer()];
        return { status: 200, body: installer() };
      },
    });
    renderAt('/agent-releases');
    const user = userEvent.setup();
    const card = await screen.findByRole('region', { name: 'Windows installer' });
    await user.click(await within(card).findByRole('button', { name: 'Upload installer' }));
    const dialog = screen.getByRole('dialog');
    await user.upload(within(dialog).getByLabelText('Installer file (.msi)'),
      new File([new Uint8Array([0xd0, 0xcf, 0x11])], 'ClassGuardAgent-0.3.0.msi'));
    expect(within(dialog).getByLabelText('Version')).toHaveValue('0.3.0');
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }));
    expect(await within(card).findByText('ClassGuardAgent-0.3.0.msi')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/agent-installers')[0]?.body).toEqual({ system: 'windows', version: '0.3.0', size: 3, notes: null });
    expect(s.callsTo('PUT /api/v1/agent-installers/i-1/parts/1')[0]?.body).toEqual({ data: 'EQ==' });
    // The Linux card is separate and still empty.
    expect(within(screen.getByRole('region', { name: 'Linux package' })).getByText(/No Linux package uploaded/)).toBeInTheDocument();
  });

  it('uploads the Linux package beside the Windows installer (map 6.4, D-264)', async () => {
    const windows = installer();
    const deb = installer({ id: 'i-2', system: 'linux', fileName: 'classguard-agent_0.4.0_amd64.deb', version: '0.4.0' });
    let items: unknown[] = [windows];
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/agent-releases': { status: 200, body: overview([]) },
      'GET /api/v1/agent-installers': () => ({ status: 200, body: { items, partSize: 2 } }),
      'POST /api/v1/agent-installers': { status: 201, body: { ...deb, state: 'uploading', partsExpected: 1, partsStored: 0 } },
      'PUT /api/v1/agent-installers/i-2/parts/0': { status: 204 },
      'POST /api/v1/agent-installers/i-2/completion': () => {
        items = [windows, deb];
        return { status: 200, body: deb };
      },
    });
    renderAt('/agent-releases');
    const user = userEvent.setup();
    const card = await screen.findByRole('region', { name: 'Linux package' });
    await user.click(await within(card).findByRole('button', { name: 'Upload installer' }));
    const dialog = screen.getByRole('dialog', { name: 'Upload Linux package' });
    await user.upload(within(dialog).getByLabelText('Package file (.deb)'),
      new File([new Uint8Array([0x21, 0x3c])], 'classguard-agent_0.4.0_amd64.deb'));
    expect(within(dialog).getByLabelText('Version')).toHaveValue('0.4.0');
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }));
    expect(await within(card).findByText('classguard-agent_0.4.0_amd64.deb')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/agent-installers')[0]?.body).toEqual({ system: 'linux', version: '0.4.0', size: 2, notes: null });
    const windowsCard = screen.getByRole('region', { name: 'Windows installer' });
    expect(within(windowsCard).getByText('ClassGuardAgent-0.3.0.msi')).toBeInTheDocument();
    expect(within(windowsCard).queryByText('classguard-agent_0.4.0_amd64.deb')).not.toBeInTheDocument();
  });
});

function installer(overrides: Partial<AgentInstaller> = {}): AgentInstaller {
  return {
    id: 'i-1', system: 'windows', version: '0.3.0', fileName: 'ClassGuardAgent-0.3.0.msi', size: 3, sha256: 'b'.repeat(64), notes: null,
    state: 'ready', createdAt: '2026-12-27T08:00:00Z', createdByName: 'Op', readyAt: '2026-12-27T08:05:00Z',
    partsExpected: 2, partsStored: 2, ...overrides,
  };
}

