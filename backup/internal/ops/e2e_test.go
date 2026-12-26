package ops

import (
	"context"
	"io"
	"log/slog"
	"os"
	"os/exec"
	"os/user"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"filippo.io/age"

	"uz.classguard/backup/internal/config"
	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
)

// TestBackupAndRestoreAgainstPostgreSQL runs the whole cycle on a temporary PostgreSQL cluster of this computer:
// set CLASSGUARD_BACKUP_PGBIN to the folder of the PostgreSQL 18 programs (for example /usr/lib/postgresql/18/bin).
func TestBackupAndRestoreAgainstPostgreSQL(t *testing.T) {
	pgbin := os.Getenv("CLASSGUARD_BACKUP_PGBIN")
	if pgbin == "" {
		t.Skip("CLASSGUARD_BACKUP_PGBIN not set")
	}
	root := t.TempDir()
	me, _ := user.Current()
	src, sock := filepath.Join(root, "src"), filepath.Join(root, "sock")
	must(t, os.Mkdir(sock, 0o700))
	pg := func(name string, args ...string) string {
		t.Helper()
		out, err := exec.Command(filepath.Join(pgbin, name), args...).CombinedOutput()
		if err != nil {
			t.Fatalf("%s %v: %v\n%s", name, args, err, out)
		}
		return strings.TrimSpace(string(out))
	}
	pg("initdb", "-D", src, "-A", "trust", "-U", me.Username, "--no-sync")
	must(t, os.WriteFile(filepath.Join(src, "pg_hba.conf"), []byte("local all all trust\nlocal replication all trust\n"), 0o600))
	pg("pg_ctl", "-D", src, "-l", filepath.Join(root, "src.log"), "-w", "-o",
		"-c listen_addresses='' -c unix_socket_directories='"+sock+"' -c port=5498", "start")
	t.Cleanup(func() { exec.Command(filepath.Join(pgbin, "pg_ctl"), "-D", src, "-m", "immediate", "stop").Run() })
	sql := func(db, q string) string {
		return pg("psql", "-h", sock, "-p", "5498", "-d", db, "-X", "-At", "-v", "ON_ERROR_STOP=1", "-c", q)
	}
	sql("postgres", "CREATE DATABASE classguard")
	sql("classguard", `CREATE SCHEMA app; CREATE SCHEMA audit;
		CREATE TABLE app.structure_version (version int); INSERT INTO app.structure_version VALUES (44);
		CREATE TABLE app.organization (id int); CREATE TABLE app.device (id int);
		CREATE TABLE app.user_session (id int, ended_at timestamptz);
		CREATE TABLE audit.organization_record (stored_at timestamptz);
		INSERT INTO app.organization VALUES (1); INSERT INTO app.user_session VALUES (1, NULL);`)

	id, _ := age.GenerateX25519Identity()
	keyFile := filepath.Join(root, "key.txt")
	must(t, os.WriteFile(keyFile, []byte(id.String()+"\n"), 0o600))
	repoDir := filepath.Join(root, "repo")
	must(t, os.Mkdir(repoDir, 0o750))
	closing := filepath.Join(root, "close.sql")
	must(t, os.WriteFile(closing, []byte("UPDATE app.user_session SET ended_at = now() WHERE ended_at IS NULL;\n"), 0o600))
	c := config.Config{Repository: repoDir, Recipient: id.Recipient().String(), WorkDir: filepath.Join(root, "work"),
		StateFile: filepath.Join(root, "state", "status.json"), PgBin: pgbin,
		Connection: "host=" + sock + " port=5498 user=" + me.Username, Slot: "classguard_backup", RetentionDays: 30,
		ShipSeconds: 5, SegmentMB: 16, TestUser: me.Username, TestDatabase: "classguard", AfterRestoreSQL: closing,
		ConfigPaths: []string{closing, filepath.Join(root, "missing")}}
	r, err := repo.Open(repoDir, c.Recipient)
	must(t, err)
	tool := &Tool{Config: c, Repo: r, Log: slog.New(slog.NewTextHandler(io.Discard, nil))}

	ctx, cancel := context.WithCancel(context.Background())
	streamDone := make(chan error, 1)
	go func() { streamDone <- tool.Stream(ctx) }()
	time.Sleep(2 * time.Second)
	must(t, tool.Base(context.Background()))
	sql("classguard", "INSERT INTO app.organization SELECT generate_series(2, 1000)")
	sql("classguard", "SELECT pg_switch_wal()")
	sql("classguard", "INSERT INTO app.device SELECT generate_series(1, 50); SELECT pg_switch_wal()")
	// Only in the unfinished segment: it must still be restored (D-22).
	sql("classguard", "INSERT INTO app.organization VALUES (1001); INSERT INTO audit.organization_record VALUES (now())")
	time.Sleep(12 * time.Second)
	cancel()
	must(t, <-streamDone)

	must(t, tool.ConfigBackup())
	must(t, tool.Prune())
	if err := tool.Verify(); err != nil {
		t.Fatalf("verify: %v", err)
	}
	rep, err := tool.RestoreTest(context.Background(), keyFile, testBinary(t))
	if err != nil {
		t.Fatalf("restore test: %v (%+v)", err, rep)
	}
	if rep.Organizations != "1001" || rep.Devices != "50" || rep.StructureVersion != "44" || !rep.ClosingStep {
		t.Fatalf("restored %+v", rep)
	}
	s, err := state.Read(c.StateFile)
	must(t, err)
	if s.LastGoodBase == nil || s.Wal == nil || !s.Verify.OK || !s.Test.OK || s.Config == nil || !s.Config.OK ||
		!strings.Contains(s.Config.Message, "missing") || s.BaseCount != 1 || s.OldestPoint == nil {
		t.Fatalf("state %+v", s)
	}
	// The configuration backup opens with the private key and holds the configured file.
	configs, _ := r.List("config")
	out, err := exec.Command(testBinary(t), "decrypt", "--identity", keyFile,
		filepath.Join(repoDir, "config", configs[0]+".age")).Output()
	must(t, err)
	cmd := exec.Command("tar", "-tz")
	cmd.Stdin = strings.NewReader(string(out))
	names, err := cmd.Output()
	must(t, err)
	if !strings.Contains(string(names), "close.sql") {
		t.Fatalf("configuration backup holds %s", names)
	}
	if entries, _ := os.ReadDir(c.WorkDir); len(entries) != 1 { // only the log spool stays
		t.Fatalf("work folder left behind: %v", entries)
	}

	// A missing segment in the middle: verification fails and a restore refuses (D-31).
	walNames, _ := r.List("wal")
	var segs []string
	for _, n := range walNames {
		if len(n) == 24 {
			segs = append(segs, n)
		}
	}
	if len(segs) < 3 {
		t.Fatalf("expected at least 3 complete segments, have %v", walNames)
	}
	must(t, os.Rename(filepath.Join(repoDir, "wal", segs[1]+".age"), filepath.Join(root, "moved")))
	if err := tool.Verify(); err == nil || !strings.Contains(err.Error(), "missing") {
		t.Fatalf("gap not found: %v", err)
	}
	if _, err := tool.Restore(keyFile, filepath.Join(root, "again"), "", testBinary(t)); err == nil ||
		!strings.Contains(err.Error(), "refused") {
		t.Fatalf("restore with a gap: %v", err)
	}
	// A damaged file is refused too.
	must(t, os.Rename(filepath.Join(root, "moved"), filepath.Join(repoDir, "wal", segs[1]+".age")))
	f, _ := os.OpenFile(filepath.Join(repoDir, "wal", segs[1]+".age"), os.O_WRONLY|os.O_APPEND, 0)
	f.Write([]byte("x"))
	f.Close()
	if _, err := tool.Restore(keyFile, filepath.Join(root, "again2"), "", testBinary(t)); err == nil ||
		!strings.Contains(err.Error(), "damaged") {
		t.Fatalf("restore with a damaged file: %v", err)
	}
}

// testBinary builds the command, which recovery calls as restore_command.
var builtBinary string

func testBinary(t *testing.T) string {
	t.Helper()
	if builtBinary == "" {
		dir, err := os.MkdirTemp("", "classguard-backup-bin-")
		must(t, err)
		bin := filepath.Join(dir, "classguard-backup")
		out, err := exec.Command("go", "build", "-o", bin, "uz.classguard/backup/cmd/classguard-backup").CombinedOutput()
		if err != nil {
			t.Fatalf("build: %v\n%s", err, out)
		}
		builtBinary = bin
	}
	return builtBinary
}

func must(t *testing.T, err error) {
	t.Helper()
	if err != nil {
		t.Fatal(err)
	}
}
