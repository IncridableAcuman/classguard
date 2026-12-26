// Package config reads the settings of classguard-backup from one JSON file (by default
// /etc/classguard/backup/backup.json). It holds no secret: the database password is in a pgpass file named here, and
// the public key cannot open anything.
package config

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"time"
)

// Default is the usual place of the file.
const Default = "/etc/classguard/backup/backup.json"

// Config is the content of the settings file.
type Config struct {
	// Repository is the backup folder on another disk or share (D-213); it must exist.
	Repository string `json:"repository"`
	// Recipient is the age public key (D-214).
	Recipient string `json:"recipient"`
	// WorkDir is a private local folder for the log stream and the base backup before encryption.
	WorkDir string `json:"workDir"`
	// StateFile is read by the server for the Backup page (D-216); it holds no secret.
	StateFile string `json:"stateFile"`
	// PgBin is the folder of the PostgreSQL programs (same major version as the server).
	PgBin string `json:"pgBin"`
	// Connection is a libpq connection string for the replication role, without a password.
	Connection string `json:"connection"`
	// PassFile is the pgpass file with the password of the replication role.
	PassFile string `json:"passFile,omitempty"`
	// Slot is the physical replication slot that keeps the log until it is written to the folder.
	Slot string `json:"slot"`
	// RetentionDays is the window of restorable points (D-215).
	RetentionDays int `json:"retentionDays"`
	// ShipSeconds is how often the unfinished segment is written to the folder (at most 60, D-22).
	ShipSeconds int `json:"shipSeconds"`
	// SegmentMB is the log segment size of the database.
	SegmentMB int `json:"segmentMB"`
	// ConfigPaths are the files and folders of the configuration backup (map 16.8).
	ConfigPaths []string `json:"configPaths"`
	// TestUser and TestDatabase are the administrator and database of a restored copy for the restore test.
	TestUser     string `json:"testUser,omitempty"`
	TestDatabase string `json:"testDatabase,omitempty"`
	// AfterRestoreSQL is the closing step (database/backup/after-restore.sql), run on the copy of a restore test.
	AfterRestoreSQL string `json:"afterRestoreSql,omitempty"`
}

// Load reads and checks the file.
func Load(path string) (Config, error) {
	var c Config
	data, err := os.ReadFile(path)
	if err != nil {
		return c, err
	}
	if err := json.Unmarshal(data, &c); err != nil {
		return c, fmt.Errorf("%s: %w", path, err)
	}
	if c.Slot == "" {
		c.Slot = "classguard_backup"
	}
	if c.RetentionDays == 0 {
		c.RetentionDays = 30
	}
	if c.ShipSeconds == 0 {
		c.ShipSeconds = 30
	}
	if c.TestUser == "" {
		c.TestUser = "postgres"
	}
	if c.TestDatabase == "" {
		c.TestDatabase = "classguard"
	}
	if c.SegmentMB == 0 {
		c.SegmentMB = 16
	}
	return c, c.check()
}

func (c Config) check() error {
	switch {
	case !filepath.IsAbs(c.Repository) || !filepath.IsAbs(c.WorkDir) || !filepath.IsAbs(c.StateFile) || !filepath.IsAbs(c.PgBin):
		return errors.New("repository, workDir, stateFile and pgBin must be absolute paths")
	case c.Connection == "":
		return errors.New("connection is missing")
	case c.ShipSeconds < 5 || c.ShipSeconds > 60:
		return errors.New("shipSeconds must be 5 to 60 (at most 5 minutes of loss, D-22)")
	case c.RetentionDays < 1 || c.RetentionDays > 3650:
		return errors.New("retentionDays must be 1 to 3650")
	case c.SegmentMB < 1 || c.SegmentMB > 1024 || c.SegmentMB&(c.SegmentMB-1) != 0:
		return errors.New("segmentMB must be a power of two up to 1024")
	}
	return nil
}

// SegmentSize in bytes.
func (c Config) SegmentSize() uint64 { return uint64(c.SegmentMB) << 20 }

// Retention as a duration.
func (c Config) Retention() time.Duration { return time.Duration(c.RetentionDays) * 24 * time.Hour }

// Program is the path of a PostgreSQL program.
func (c Config) Program(name string) string { return filepath.Join(c.PgBin, name) }

// Env is the environment for PostgreSQL programs: the pgpass file, no other PG variables.
func (c Config) Env() []string {
	var env []string
	for _, kv := range os.Environ() {
		if len(kv) >= 2 && kv[:2] == "PG" {
			continue
		}
		env = append(env, kv)
	}
	if c.PassFile != "" {
		env = append(env, "PGPASSFILE="+c.PassFile)
	}
	return env
}
