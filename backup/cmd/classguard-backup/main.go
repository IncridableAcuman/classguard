// Command classguard-backup backs up the ClassGuard database and configuration to a folder outside the server,
// encrypted with a public key, and restores it (map section 16; D-06, D-22, D-213 to D-217).
//
//	classguard-backup keygen KEYFILE           make a key pair: private key to KEYFILE (keep it offline), public key printed
//	classguard-backup stream                   receive the log continuously (service)
//	classguard-backup daily                    base backup, configuration backup, retention, verification (timer)
//	classguard-backup base|config|prune|verify one step
//	classguard-backup restore --identity KEY --target DIR [--base NAME]
//	classguard-backup restore-test --identity KEY
//	classguard-backup wal-fetch --repository DIR --identity KEY NAME DEST   (restore_command)
//	classguard-backup status
//
// Every command but keygen and wal-fetch reads --config (default /etc/classguard/backup/backup.json).
package main

import (
	"context"
	"errors"
	"flag"
	"fmt"
	"log/slog"
	"os"
	"os/signal"
	"syscall"

	"filippo.io/age"

	"uz.classguard/backup/internal/config"
	"uz.classguard/backup/internal/ops"
	"uz.classguard/backup/internal/repo"
	"uz.classguard/backup/internal/state"
)

func main() {
	if len(os.Args) < 2 {
		usage()
	}
	log := slog.New(slog.NewTextHandler(os.Stderr, nil))
	cmd, args := os.Args[1], os.Args[2:]
	var err error
	switch cmd {
	case "keygen":
		err = keygen(args)
	case "wal-fetch":
		err = walFetch(args)
	default:
		err = withTool(cmd, args, log)
	}
	if err != nil {
		if errors.Is(err, ops.ErrNotFound) {
			os.Exit(1) // normal end of recovery; nothing printed
		}
		fmt.Fprintln(os.Stderr, "classguard-backup:", err)
		os.Exit(1)
	}
}

func usage() {
	fmt.Fprintln(os.Stderr, "usage: classguard-backup keygen|stream|daily|base|config|prune|verify|restore|restore-test|wal-fetch|status [options]")
	os.Exit(2)
}

func keygen(args []string) error {
	if len(args) != 1 {
		return errors.New("usage: classguard-backup keygen KEYFILE")
	}
	id, err := age.GenerateX25519Identity()
	if err != nil {
		return err
	}
	f, err := os.OpenFile(args[0], os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o600)
	if err != nil {
		return fmt.Errorf("private key file (never overwritten): %w", err)
	}
	if _, err := fmt.Fprintf(f, "# ClassGuard backup private key. Keep it offline; needed for every restore.\n# public key: %s\n%s\n",
		id.Recipient(), id); err != nil {
		f.Close()
		return err
	}
	if err := f.Close(); err != nil {
		return err
	}
	fmt.Println(id.Recipient())
	return nil
}

func walFetch(args []string) error {
	fs := flag.NewFlagSet("wal-fetch", flag.ContinueOnError)
	dir := fs.String("repository", "", "backup folder")
	identity := fs.String("identity", "", "private key file")
	if err := fs.Parse(args); err != nil {
		return err
	}
	if fs.NArg() != 2 || *dir == "" || *identity == "" {
		return errors.New("usage: wal-fetch --repository DIR --identity KEY NAME DEST")
	}
	r, err := repo.Open(*dir, "")
	if err != nil {
		return err
	}
	return ops.WalFetch(r, *identity, fs.Arg(0), fs.Arg(1))
}

func withTool(cmd string, args []string, log *slog.Logger) error {
	fs := flag.NewFlagSet(cmd, flag.ContinueOnError)
	path := fs.String("config", config.Default, "settings file")
	identity := fs.String("identity", "", "private key file (restore, restore-test)")
	target := fs.String("target", "", "empty folder for the restored data directory (restore)")
	base := fs.String("base", "", "base backup to start from (restore; default the newest)")
	if err := fs.Parse(args); err != nil {
		return err
	}
	c, err := config.Load(*path)
	if err != nil {
		return err
	}
	if cmd == "status" {
		s, err := state.Read(c.StateFile)
		if err != nil {
			return err
		}
		return printState(s)
	}
	r, err := repo.Open(c.Repository, c.Recipient)
	if err != nil {
		return err
	}
	t := &ops.Tool{Config: c, Repo: r, Log: log}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	self, err := os.Executable()
	if err != nil {
		return err
	}
	switch cmd {
	case "stream":
		return t.Stream(ctx)
	case "base":
		return t.Base(ctx)
	case "config":
		return t.ConfigBackup()
	case "prune":
		return t.Prune()
	case "verify":
		return t.Verify()
	case "daily":
		// Each step runs even when an earlier one failed; the first failure is returned.
		errs := []error{t.Base(ctx)}
		if len(c.ConfigPaths) > 0 {
			errs = append(errs, t.ConfigBackup())
		}
		errs = append(errs, t.Prune(), t.Verify())
		return errors.Join(errs...)
	case "restore":
		if *identity == "" || *target == "" {
			return errors.New("restore needs --identity and --target")
		}
		out, err := t.Restore(*identity, *target, *base, self)
		if err != nil {
			return err
		}
		fmt.Printf("Prepared %s from base backup %s with %d log files up to %s.\n"+
			"Next: start PostgreSQL on it; when recovery has ended run database/backup/after-restore.sql as the administrator,\n"+
			"remove restore_command from postgresql.auto.conf, then start the server (runbook: docs/operations/BACKUP_AND_RESTORE.md).\n",
			*target, out.Base.Name, out.Files, out.To)
		return nil
	case "restore-test":
		if *identity == "" {
			return errors.New("restore-test needs --identity")
		}
		rep, err := t.RestoreTest(ctx, *identity, self)
		if err == nil {
			fmt.Println(rep.Message)
		}
		return err
	}
	usage()
	return nil
}
