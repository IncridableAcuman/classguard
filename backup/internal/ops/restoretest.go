package ops

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
)

// TestReport is the result of one restore test, kept in tests/<time>.json; it holds counts, no data.
type TestReport struct {
	Name             string    `json:"name"`
	At               time.Time `json:"at"`
	OK               bool      `json:"ok"`
	Message          string    `json:"message"`
	Base             string    `json:"base,omitempty"`
	LastSegment      string    `json:"lastSegment,omitempty"`
	Seconds          float64   `json:"seconds"`
	StructureVersion string    `json:"structureVersion,omitempty"`
	Organizations    string    `json:"organizations,omitempty"`
	Devices          string    `json:"devices,omitempty"`
	NewestAudit      string    `json:"newestAudit,omitempty"`
	ClosingStep      bool      `json:"closingStep"`
}

const testPort = "5499"

// RestoreTest restores the newest point into a private temporary folder, starts PostgreSQL on it with a socket
// only this account can reach, checks that recovery ended and the data can be read, runs the closing step, stops and
// deletes the copy (map 16.6). The result is written to the folder and to the state file.
func (t *Tool) RestoreTest(ctx context.Context, identityFile, tool string) (TestReport, error) {
	started := t.now()
	rep := TestReport{Name: started.Format(repo.TimeFormat), At: started}
	err := t.restoreTest(ctx, identityFile, tool, &rep)
	rep.OK = err == nil
	rep.Seconds = time.Since(started).Seconds()
	if err != nil {
		rep.Message = tail(err.Error(), 500)
	}
	data, _ := json.MarshalIndent(rep, "", "  ")
	if dir := filepath.Join(t.Repo.Dir, "tests"); os.MkdirAll(dir, 0o750) == nil {
		_ = repo.WriteFileAtomic(filepath.Join(dir, rep.Name+".json"), data, 0o640)
	}
	t.update(func(s *state.State) {
		s.Test = &state.Result{At: started, OK: rep.OK, Message: rep.Message, Seconds: rep.Seconds, Name: rep.Base,
			Position: rep.LastSegment}
	})
	return rep, err
}

func (t *Tool) restoreTest(ctx context.Context, identityFile, tool string, rep *TestReport) error {
	if err := os.MkdirAll(t.Config.WorkDir, 0o700); err != nil {
		return err
	}
	work, err := os.MkdirTemp(t.Config.WorkDir, "restore-test-")
	if err != nil {
		return err
	}
	keepLog := false
	defer func() {
		if !keepLog {
			os.RemoveAll(work)
			return
		}
		// Only the server log is kept for the reason of a failure; the data is removed.
		os.RemoveAll(filepath.Join(work, "data"))
	}()
	data := filepath.Join(work, "data")
	sock := filepath.Join(work, "sock")
	hba := filepath.Join(work, "hba.conf")
	logFile := filepath.Join(work, "server.log")
	if err := os.Mkdir(sock, 0o700); err != nil {
		return err
	}
	if err := os.WriteFile(hba, []byte("local all all trust\n"), 0o600); err != nil {
		return err
	}
	restored, err := t.Restore(identityFile, data, "", tool)
	if err != nil {
		return err
	}
	rep.Base, rep.LastSegment = restored.Base.Name, restored.To
	opts := fmt.Sprintf("-c listen_addresses='' -c unix_socket_directories='%s' -c port=%s -c hba_file='%s'"+
		" -c ssl=off -c archive_mode=off", sock, testPort, hba)
	if _, err := t.run(ctx, "pg_ctl", "-D", data, "-l", logFile, "-w", "-t", "3600", "-o", opts, "start"); err != nil {
		keepLog = true
		return fmt.Errorf("the restored copy did not start (log kept in %s): %w", logFile, err)
	}
	defer func() {
		stop, cancel := context.WithTimeout(context.Background(), 2*time.Minute)
		defer cancel()
		if _, err := t.run(stop, "pg_ctl", "-D", data, "-m", "fast", "-w", "stop"); err != nil {
			t.Log.Error("restored copy not stopped", "error", err)
		}
	}()
	query := func(sql string) (string, error) {
		out, err := t.run(ctx, "psql", "-h", sock, "-p", testPort, "-U", t.Config.TestUser, "-d", t.Config.TestDatabase,
			"-X", "-At", "-v", "ON_ERROR_STOP=1", "-c", sql)
		return strings.TrimSpace(out), err
	}
	// Connections are accepted while the log is still replayed (hot standby): wait until recovery has ended.
	deadline := time.Now().Add(time.Hour)
	for {
		recovering, err := query("SELECT pg_is_in_recovery()")
		if err != nil {
			keepLog = true
			return err
		}
		if recovering == "f" {
			break
		}
		if time.Now().After(deadline) {
			keepLog = true
			return errors.New("recovery of the copy did not end within an hour")
		}
		select {
		case <-ctx.Done():
			return ctx.Err()
		case <-time.After(time.Second):
		}
	}
	if rep.StructureVersion, err = query("SELECT version FROM app.structure_version"); err != nil {
		return err
	}
	if rep.Organizations, err = query("SELECT count(*) FROM app.organization"); err != nil {
		return err
	}
	if rep.Devices, err = query("SELECT count(*) FROM app.device"); err != nil {
		return err
	}
	if rep.NewestAudit, err = query("SELECT coalesce(to_char(max(stored_at) AT TIME ZONE 'UTC'," +
		" 'YYYY-MM-DD\"T\"HH24:MI:SS\"Z\"'), '-') FROM audit.organization_record"); err != nil {
		return err
	}
	if t.Config.AfterRestoreSQL != "" {
		if _, err := t.run(ctx, "psql", "-h", sock, "-p", testPort, "-U", t.Config.TestUser, "-d",
			t.Config.TestDatabase, "-X", "-q", "-1", "-v", "ON_ERROR_STOP=1", "-f", t.Config.AfterRestoreSQL); err != nil {
			return fmt.Errorf("closing step: %w", err)
		}
		open, err := query("SELECT count(*) FROM app.user_session WHERE ended_at IS NULL")
		if err != nil {
			return err
		}
		if open != "0" {
			return fmt.Errorf("closing step left %s sessions open", open)
		}
		rep.ClosingStep = true
	}
	rep.Message = fmt.Sprintf("restored to %s: structure version %s, %s organizations, %s devices, newest audit record %s",
		rep.LastSegment, rep.StructureVersion, rep.Organizations, rep.Devices, rep.NewestAudit)
	t.Log.Info("restore test passed", "result", rep.Message)
	return nil
}
